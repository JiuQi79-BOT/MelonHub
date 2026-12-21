package com.melonhub.rbac.service.fullpower.application;

import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** FullPower 高频身份查询，使用 R2DBC 读取 MySQL 并返回与 MVC 契约一致的字段。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerReactiveIdentityService implements ReactiveIdentityUseCase {
    private static final String AUDIENCE = "course-project-management";

    private final DatabaseClient database;
    private final IdentityTokenService tokens;

    public FullPowerReactiveIdentityService(DatabaseClient database, IdentityTokenService tokens) {
        this.database = database;
        this.tokens = tokens;
    }

    @Override
    public Mono<Map<String, Object>> currentUser(String authorization) {
        String token = bearer(authorization);
        IdentityTokenService.Claims claims = tokens.verify(token, AUDIENCE);
        String hash = Credentials.hash(token);
        return database.sql("""
                        SELECT u.id, u.external_id, u.name
                        FROM identity_sessions s JOIN users u ON u.id = s.user_id
                        WHERE s.token_hash = :token AND s.audience = :audience
                          AND s.revoked_at IS NULL AND s.expires_at > CURRENT_TIMESTAMP AND u.enabled = TRUE
                        """)
                .bind("token", hash).bind("audience", AUDIENCE).map((row, metadata) -> Map.of(
                        "id", row.get("id", Long.class), "externalId", row.get("external_id", String.class),
                        "name", row.get("name", String.class))).one()
                .switchIfEmpty(Mono.error(ApiException.unauthorized()))
                .flatMap(user -> permissions((Long) user.get("id"), claims.subject()).map(values -> {
                    Map<String, Object> response = new LinkedHashMap<>();
                    response.put("subject", user.get("externalId"));
                    response.put("roles", values.roles());
                    response.put("permissions", values.permissions());
                    response.put("name", user.get("name"));
                    response.put("no", user.get("externalId"));
                    return response;
                }));
    }

    private Mono<PermissionView> permissions(long userId, String externalId) {
        Mono<List<String>> roles = database.sql("""
                        SELECT DISTINCT r.code FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                        JOIN applications a ON a.id = ur.application_id
                        WHERE ur.user_id = :user AND a.code = :audience AND r.enabled = TRUE
                          AND (ur.expires_at IS NULL OR ur.expires_at > CURRENT_TIMESTAMP)
                        ORDER BY r.code
                        """)
                .bind("user", userId).bind("audience", AUDIENCE).map((row, metadata) -> row.get("code", String.class)).all().collectList();
        Mono<List<String>> permissions = database.sql("""
                        SELECT DISTINCT p.code FROM user_roles ur
                        JOIN roles r ON r.id = ur.role_id JOIN role_permissions rp ON rp.role_id = r.id
                        JOIN permissions p ON p.id = rp.permission_id JOIN applications a ON a.id = ur.application_id
                        WHERE ur.user_id = :user AND a.code = :audience AND r.enabled = TRUE
                          AND (ur.expires_at IS NULL OR ur.expires_at > CURRENT_TIMESTAMP)
                        ORDER BY p.code
                        """)
                .bind("user", userId).bind("audience", AUDIENCE).map((row, metadata) -> row.get("code", String.class)).all().collectList();
        return Mono.zip(roles, permissions).map(tuple -> new PermissionView(tuple.getT1().stream().map(String::toLowerCase).toList(), tuple.getT2()));
    }

    private static String bearer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) throw ApiException.unauthorized();
        return authorization.substring(7).trim();
    }

    private record PermissionView(List<String> roles, List<String> permissions) {
    }
}
