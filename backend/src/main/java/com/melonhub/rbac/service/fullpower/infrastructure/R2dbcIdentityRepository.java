package com.melonhub.rbac.service.fullpower.infrastructure;

import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.integrity.RecordProtection;
import com.melonhub.rbac.service.port.identity.IdentityGateway;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/** 非阻塞身份查询和条件写会话。时间使用 Unix 微秒，避免 JVM 与 MySQL 时区不一致。 */
@org.springframework.stereotype.Repository
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class R2dbcIdentityRepository implements IdentityGateway {
    private final DatabaseClient db;
    private final RecordProtection security;
    private final TransactionalOperator tx;
    private final AtomicLong queries = new AtomicLong();
    private static final String USER = """
            u.id uid,u.external_id,u.name,u.email,u.position,u.telephone,u.enabled user_enabled,u.active_department_id,
            u.context_version,u.signature user_signature,u.name_index,
            CAST(UNIX_TIMESTAMP(u.created_at)*1000000 AS SIGNED) created_micros
            """;

    public R2dbcIdentityRepository(DatabaseClient db, RecordProtection security) {
        this.db = db;
        this.security = security;
        this.tx = TransactionalOperator.create(new R2dbcTransactionManager(db.getConnectionFactory()));
    }

    public long queryCount() { return queries.get(); }

    private DatabaseClient.GenericExecuteSpec sql(String text) {
        queries.incrementAndGet();
        return db.sql(text);
    }

    private record Account(long id, String no, String name, Instant expiry) {}
    private static Instant instant(Row row, String key) {
        Long value = row.get(key, Long.class);
        return value == null ? null : Instant.ofEpochSecond(value / 1000000, (value % 1000000) * 1000);
    }

    private Account account(Row row) {
        long uid = row.get("uid", Long.class);
        String name = security.decrypt(row.get("name", String.class));
        String no = row.get("external_id", String.class);
        boolean enabled = Boolean.TRUE.equals(row.get("user_enabled", Boolean.class));
        security.verify(row.get("user_signature", String.class), "users", uid, name, no,
                row.get("email", String.class), row.get("position", String.class), security.decrypt(row.get("telephone", String.class)),
                enabled, row.get("active_department_id", Long.class), row.get("context_version", Long.class),
                instant(row, "created_micros"), row.get("name_index", String.class));
        if (!enabled) throw ApiException.unauthorized();
        return new Account(uid, no, name, instant(row, "expiry"));
    }

    @Override
    public Mono<Credential> credential(String username) {
        return sql("SELECT " + USER + """
                ,NULL expiry,c.password_hash FROM identity_credentials c JOIN users u ON c.user_id=u.id
                WHERE c.username=:name AND c.enabled=1 AND c.username=u.external_id
                """).bind("name", username).map((row, meta) -> {
                    Account user = account(row);
                    return new Credential(user.id(), user.no(), row.get("password_hash", String.class));
                }).one().switchIfEmpty(Mono.error(ApiException.unauthorized()));
    }

    @Override
    public Mono<Void> create(Credential c, String hash, String audience, Instant expiry) {
        return sql("""
                INSERT INTO identity_sessions(token_hash,user_id,audience,expires_at)
                SELECT :hash,u.id,:audience,FROM_UNIXTIME(:expires) FROM users u
                JOIN identity_credentials c ON u.id=c.user_id
                WHERE u.id=:id AND u.enabled=1 AND c.enabled=1 AND u.external_id=:name
                AND c.username=:name AND BINARY c.password_hash=BINARY :password
                """).bind("hash", hash).bind("audience", audience).bind("expires", expiry.getEpochSecond())
                .bind("id", c.id()).bind("name", c.username()).bind("password", c.hash()).fetch().rowsUpdated()
                .flatMap(count -> count == 1 ? Mono.<Void>empty() : Mono.error(ApiException.unauthorized()));
    }

    @Override
    public Mono<View> view(String hash, String primary, String application, String subject, boolean legacy) {
        return sql("SELECT " + USER + """
                ,CAST(UNIX_TIMESTAMP(s.expires_at)*1000000 AS SIGNED) expiry FROM identity_sessions s
                JOIN users u ON u.id=s.user_id WHERE s.token_hash=:hash AND s.audience=:primary
                AND s.revoked_at IS NULL AND s.expires_at>CURRENT_TIMESTAMP(6)
                """).bind("hash", hash).bind("primary", primary).map((row, meta) -> account(row)).one()
                .filter(user -> user.no().equals(subject)).switchIfEmpty(Mono.error(ApiException.unauthorized()))
                .flatMap(user -> app(application, legacy).flatMap(app -> legacy ? legacy(user, app) : global(user, app)))
                .as(tx::transactional);
    }

    @Override
    public Mono<Void> requireLogin(long id, String application) {
        return app(application, false).flatMap(app -> global(new Account(id, "", "", Instant.MAX), app))
                .as(tx::transactional).then();
    }

    private Mono<Long> app(String code, boolean legacy) {
        return sql("SELECT id,enabled FROM applications WHERE code=:code").bind("code", code)
                .map((r,m) -> {
                    if (!Boolean.TRUE.equals(r.get("enabled", Boolean.class))) throw ApiException.forbidden("目标应用已停用");
                    return r.get("id", Long.class);
                }).one().switchIfEmpty(legacy ? Mono.just(0L) : Mono.error(ApiException.forbidden("未获授权登录目标应用")));
    }

    private Mono<View> legacy(Account user, long app) {
        return sql("""
                WITH RECURSIVE assigned(id,root,expiry) AS (
                    SELECT r.id,r.id,CAST(UNIX_TIMESTAMP(u.expires_at)*1000000 AS SIGNED)
                    FROM user_roles u JOIN roles r ON r.id=u.role_id
                    WHERE u.user_id=:user AND u.application_id=:app AND r.enabled=1
                      AND (u.expires_at IS NULL OR u.expires_at>CURRENT_TIMESTAMP(6))
                    UNION DISTINCT
                    SELECT i.parent_role_id,a.root,a.expiry FROM role_inheritances i JOIN assigned a ON a.id=i.child_role_id
                )
                SELECT r.code role_code,p.code permission_code,a.expiry,a.root,r.id role_id,
                       u.department_id dept,u.granted_by,u.grant_id,u.signature grant_signature,
                       CAST(UNIX_TIMESTAMP(u.granted_at)*1000000 AS SIGNED) granted,
                       rp.permission_id,rp.department_id link_dept,rp.application_id link_app,rp.signature link_signature
                FROM assigned a JOIN roles r ON r.id=a.id AND r.enabled=1
                JOIN user_roles u ON u.role_id=a.root AND u.user_id=:user
                LEFT JOIN role_permissions rp ON rp.role_id=r.id LEFT JOIN permissions p ON p.id=rp.permission_id
                """).bind("user", user.id()).bind("app", app).map((r,m) -> {
                    Instant expiry = instant(r, "expiry");
                    security.verify(r.get("grant_signature", String.class), "domain-grant", user.id(),
                            r.get("root", Long.class), r.get("dept", Long.class), app, expiry,
                            r.get("granted_by", String.class), instant(r, "granted"), r.get("grant_id", String.class));
                    Long permission = r.get("permission_id", Long.class);
                    if (permission != null) security.verify(r.get("link_signature", String.class), "domain-permission",
                            r.get("role_id", Long.class), permission, r.get("link_dept", Long.class), r.get("link_app", Long.class));
                    return new LegacyRole(r.get("role_code", String.class), r.get("permission_code", String.class), expiry);
                }).all().collectList().map(rows -> {
                    TreeSet<String> roles = new TreeSet<>(), codes = new TreeSet<>();
                    Instant expiry = user.expiry();
                    for (LegacyRole row : rows) {
                        roles.add(row.role());
                        if (row.code() != null) codes.add(row.code());
                        if (row.expiry() != null && row.expiry().isBefore(expiry)) expiry = row.expiry();
                    }
                    return new View(user.no(), user.name(), roles.stream().map(r -> r.toLowerCase(Locale.ROOT)).toList(),
                            List.copyOf(codes), List.copyOf(codes), expiry);
                });
    }
    private record LegacyRole(String role, String code, Instant expiry) {}

    private record Grant(long role, Instant expiry) {}
    private record Node(long id, Long parent, String kind, String code, boolean enabled) {}
    private record Operation(long id, String authority, boolean enabled, Long permission) {}

    private Mono<View> global(Account user, long app) {
        return sql("""
                SELECT id,role_id,grant_id,granted_by,signature,
                CAST(UNIX_TIMESTAMP(expires_at)*1000000 AS SIGNED) expiry FROM global_role_grants WHERE user_id=:user
                """).bind("user", user.id()).map((r,m) -> {
                    long role = r.get("role_id", Long.class);
                    Instant expiry = instant(r, "expiry");
                    security.verify(r.get("signature", String.class), "grants", r.get("id", Long.class), user.id(), role,
                            r.get("grant_id", String.class), r.get("granted_by", String.class), expiry);
                    return new Grant(role, expiry);
                }).all().collectList().flatMap(grants -> permissions(user, app, grants));
    }

    private Mono<View> permissions(Account user, long app, List<Grant> grants) {
        Instant now = Instant.now();
        List<Long> roots = grants.stream().filter(g -> g.expiry() == null || g.expiry().isAfter(now)).map(Grant::role).toList();
        if (roots.isEmpty()) return Mono.error(ApiException.forbidden("未获授权登录目标应用"));
        Instant expiry = grants.stream().map(Grant::expiry).filter(Objects::nonNull).filter(x -> x.isAfter(now))
                .filter(x -> x.isBefore(user.expiry())).min(Comparator.naturalOrder()).orElse(user.expiry());
        Map<Long, String> roles = new HashMap<>(), seals = new HashMap<>();
        Map<Long, Set<Long>> links = new HashMap<>();
        return sql("""
                WITH RECURSIVE granted(id) AS (
                    SELECT id FROM global_roles WHERE enabled=1 AND id IN (:roots)
                    UNION DISTINCT
                    SELECT p.id FROM granted g JOIN global_role_inheritances e ON e.role_id=g.id
                    JOIN global_roles p ON p.id=e.parent_id AND p.enabled=1
                )
                SELECT r.id,r.code,s.signature seal,l.permission_id,l.signature FROM granted g
                JOIN global_roles r ON g.id=r.id LEFT JOIN role_permission_seals s ON s.role_id=g.id
                LEFT JOIN global_role_permissions l ON l.role_id=g.id
                """).bind("roots", roots).map((r,m) -> {
                    long role = r.get("id",Long.class);
                    roles.put(role,r.get("code",String.class));
                    seals.put(role,r.get("seal",String.class));
                    Long permission = r.get("permission_id",Long.class);
                    Set<Long> ids = links.computeIfAbsent(role, k -> new TreeSet<>());
                    if (permission != null) {
                        security.verify(r.get("signature",String.class), "link", role, permission);
                        ids.add(permission);
                    }
                    return role;
                }).all().then(Mono.defer(() -> {
                    links.forEach((id, ids) -> security.verify(seals.get(id), "permissions", id, ids));
                    return sql("SELECT id,parent_id,kind,code,enabled FROM application_permissions WHERE application_id=:app")
                            .bind("app",app).map((r,m) -> new Node(r.get("id",Long.class),r.get("parent_id",Long.class),
                                    r.get("kind",String.class),r.get("code",String.class),r.get("enabled",Boolean.class)))
                            .all().collectMap(Node::id);
                })).flatMap(tree -> {
                    TreeSet<String> names = new TreeSet<>(), ui = new TreeSet<>();
                    Set<Long> effective = new HashSet<>();
                    links.forEach((role, ids) -> {
                        if (!Collections.disjoint(ids, tree.keySet())) names.add(roles.get(role));
                        for (long id : ids) {
                            Set<Long> path = new HashSet<>();
                            for (Node node = tree.get(id); node != null && node.enabled() && path.add(node.id());
                                    node = node.parent() == null ? null : tree.get(node.parent())) {
                                if (node.kind().equals("LOGIN")) { effective.addAll(path); break; }
                            }
                        }
                    });
                    if (effective.isEmpty()) return Mono.error(ApiException.forbidden("未获授权登录目标应用"));
                    effective.stream().map(tree::get).filter(node -> !node.kind().equals("LOGIN")).map(Node::code).forEach(ui::add);
                    return operations(app,effective).map(operations -> new View(user.no(), user.name(), List.copyOf(names),
                            List.copyOf(ui), operations, expiry));
                });
    }

    private Mono<List<String>> operations(long app, Set<Long> permissions) {
        return sql("""
                SELECT a.id,COALESCE(a.authority_code,a.code) authority,a.enabled,p.permission_id
                FROM application_apis a LEFT JOIN application_api_permissions p ON a.id=p.api_id WHERE a.application_id=:app
                """).bind("app",app).map((r,m) -> new Operation(r.get("id",Long.class),r.get("authority",String.class),
                        r.get("enabled",Boolean.class),r.get("permission_id",Long.class))).all().collectList().map(rows -> {
                    Map<String, Map<Long,Boolean>> grouped = new TreeMap<>();
                    for (Operation row : rows) grouped.computeIfAbsent(row.authority(), a -> new HashMap<>())
                            .merge(row.id(), row.enabled() && row.permission() != null && permissions.contains(row.permission()), Boolean::logicalOr);
                    return grouped.entrySet().stream().filter(e -> !e.getValue().containsValue(false)).map(Map.Entry::getKey).toList();
                });
    }
}
