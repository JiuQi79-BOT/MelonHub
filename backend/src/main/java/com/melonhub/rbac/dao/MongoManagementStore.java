package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.RbacUseCase;
import com.melonhub.rbac.service.port.WebhookUseCase;
import jakarta.validation.Validator;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.annotation.Transactional;

/** MongoDB 的控制台组织、员工、软件及密钥维护。 */
@Transactional(readOnly = true)
public class MongoManagementStore implements AuthorizationSubjects {
    private static final String USERS = "users";
    private static final String DEPARTMENTS = "departments";
    private static final String MEMBERS = "memberships";
    private static final String APPLICATIONS = "applications";
    private static final String KEYS = "applicationKeys";
    private static final String COUNTERS = "managementSequences";

    private final MongoTemplate mongo;
    private final IdentitySessionStore identities;
    private final MongoAuthorizationStore authorization;
    private final MongoCourseAuditStore audit;
    private final WebhookUseCase webhooks;
    private final Validator validator;

    public MongoManagementStore(MongoTemplate mongo, IdentitySessionStore identities, MongoAuthorizationStore authorization,
                                MongoCourseAuditStore audit, WebhookUseCase webhooks, Validator validator) {
        this.mongo = mongo;
        this.identities = identities;
        this.authorization = authorization;
        this.audit = audit;
        this.webhooks = webhooks;
        this.validator = validator;
    }

    public void initialize() {
        for (String collection : List.of(USERS, DEPARTMENTS, MEMBERS, APPLICATIONS, KEYS)) {
            Document last = mongo.findOne(new Query().with(Sort.by(Sort.Direction.DESC, "_id")).limit(1), Document.class, collection);
            mongo.upsert(byId(collection), new Update().max("value", last == null ? 0L : id(last)), COUNTERS);
        }
        for (String collection : List.of(DEPARTMENTS, APPLICATIONS)) {
            mongo.indexOps(collection).createIndex(new Index().on("code", Sort.Direction.ASC).unique());
        }
        mongo.indexOps(DEPARTMENTS).createIndex(new Index().on("name", Sort.Direction.ASC).unique());
        mongo.indexOps(USERS).createIndex(new Index().on("externalId", Sort.Direction.ASC).unique());
        mongo.indexOps(MEMBERS).createIndex(new Index().on("userId", Sort.Direction.ASC).on("departmentId", Sort.Direction.ASC).unique());
    }

    @Override
    @Transactional
    public List<Long> lockUsers(Collection<Long> ids) {
        List<Long> found = new ArrayList<>();
        for (long id : ids.stream().distinct().sorted().toList()) {
            if (mongo.updateFirst(byId(id), new Update().inc("identityRevision", 1), USERS).getMatchedCount() == 1) found.add(id);
        }
        return found;
    }

    @Override
    public Optional<Map<String, Object>> user(long id) {
        return Optional.ofNullable(mongo.findById(id, Document.class, USERS)).map(this::userView);
    }

    @Override
    public boolean applicationExists(long id) { return mongo.exists(byId(id), APPLICATIONS); }

    public Map<String, Object> users(String keyword, Long department, Boolean enabled, Collection<Long> scope, int page, int size) {
        Query filter = new Query();
        if (department != null || scope != null) {
            Collection<Long> departments = department != null && (scope == null || scope.contains(department))
                    ? Set.of(department) : department == null ? scope : Set.of();
            var ids = mongo.findDistinct(query(where("departmentId").in(departments)), "userId", MEMBERS, Long.class);
            filter.addCriteria(where("_id").in(ids));
        }
        if (enabled != null) filter.addCriteria(where("enabled").is(enabled));
        if (keyword != null && !keyword.isBlank()) {
            Pattern text = Pattern.compile(Pattern.quote(keyword.strip()), Pattern.CASE_INSENSITIVE);
            filter.addCriteria(new Criteria().orOperator(where("name").regex(text), where("externalId").regex(text)));
        }
        long total = mongo.count(filter, USERS);
        List<Document> users = mongo.find(filter.with(Sort.by("_id")).skip((long) (page - 1) * size).limit(size), Document.class, USERS);
        Map<Long, List<Long>> memberships = new HashMap<>();
        if (!users.isEmpty()) {
            var memberQuery = query(where("userId").in(users.stream().map(MongoManagementStore::id).toList())).with(Sort.by("departmentId"));
            memberQuery.fields().include("userId", "departmentId");
            for (Document link : mongo.find(memberQuery, Document.class, MEMBERS)) {
                memberships.computeIfAbsent(link.get("userId", Number.class).longValue(), ignored -> new ArrayList<>())
                        .add(link.get("departmentId", Number.class).longValue());
            }
        }
        List<Map<String, Object>> rows = users.stream().map(user -> userView(user, memberships.getOrDefault(id(user), List.of()))).toList();
        return RbacUseCase.page(rows, total, page, size);
    }

    @Transactional
    public Map<String, Object> importUsers(Requests.UserImport body, String actor) {
        authorization.lockConfiguration();
        Set<String> codes = body.users().stream().filter(java.util.Objects::nonNull).map(Requests.UserImportRow::departmentCodes)
                .filter(java.util.Objects::nonNull).flatMap(Collection::stream).collect(java.util.stream.Collectors.toSet());
        Map<String, Long> departmentIds = new java.util.HashMap<>();
        for (Document department : mongo.find(query(where("code").in(codes)), Document.class, DEPARTMENTS)) {
            departmentIds.put(department.getString("code"), id(department));
        }
        int created = 0, updated = 0, line = 0;
        var failures = new ArrayList<Map<String, Object>>();
        for (Requests.UserImportRow row : body.users()) {
            line++;
            try {
                if (row == null) throw ApiException.bad("该行为空");
                var violations = validator.validate(row);
                if (!violations.isEmpty()) throw ApiException.bad("该行字段缺失或格式不正确");
                var wanted = new java.util.LinkedHashSet<Long>();
                for (String code : row.departmentCodes()) {
                    Long department = departmentIds.get(code);
                    if (department == null) throw ApiException.missing("部门编码不存在: " + code);
                    wanted.add(department);
                }
                Document existing = mongo.findOne(query(where("externalId").is(row.externalId())), Document.class, USERS);
                long userId;
                if (existing == null) {
                    userId = next(USERS);
                    mongo.insert(new Document("_id", userId).append("name", row.name().strip()).append("externalId", row.externalId())
                            .append("email", row.email() == null ? "" : row.email().strip()).append("position", row.position())
                            .append("telephone", row.telephone()).append("enabled", true).append("createdAt", new Date()), USERS);
                    created++;
                } else {
                    userId = id(existing);
                    if (lockUsers(Set.of(userId)).isEmpty()) throw ApiException.missing("用户不存在");
                    mongo.updateFirst(byId(userId), new Update().set("name", row.name().strip())
                            .set("email", row.email() == null ? "" : row.email().strip()).set("position", row.position())
                            .set("telephone", row.telephone()), USERS);
                    updated++;
                }
                var memberships = new java.util.HashSet<>(memberDepartments(userId));
                for (long department : wanted) {
                    if (memberships.add(department)) {
                        mongo.insert(new Document("_id", next(MEMBERS)).append("userId", userId).append("departmentId", department), MEMBERS);
                    }
                }
            } catch (ApiException error) {
                var failure = new LinkedHashMap<String, Object>();
                failure.put("line", line);
                failure.put("externalId", row == null ? null : row.externalId());
                failure.put("error", error.getMessage());
                failures.add(failure);
            }
        }
        audit.audit(actor, "USER_IMPORTED", "users", null, null,
                "新建 " + created + "，更新 " + updated + "，失败 " + failures.size());
        return Map.of("created", created, "updated", updated, "failed", failures);
    }

    public List<Map<String, Object>> departments(Collection<Long> visible) {
        return mongo.find(visible(visible).with(Sort.by("_id")), Document.class, DEPARTMENTS).stream().map(row -> {
            long id = id(row);
            var view = view(row, "name", "code", "parentId", "managerName", "createdAt");
            view.put("memberCount", mongo.count(query(where("departmentId").is(id)), MEMBERS));
            view.put("roleCount", 0);
            return (Map<String, Object>) view;
        }).toList();
    }

    @Transactional
    public Map<String, Object> importDepartments(Requests.DepartmentImport input, String actor) {
        authorization.lockConfiguration();
        var existing = new HashMap<String, Document>();
        for (Document department : mongo.findAll(Document.class, DEPARTMENTS)) existing.put(department.getString("code"), department);
        var incomingCodes = new HashSet<String>();
        var incomingNames = new HashSet<String>();
        int created = 0;
        for (Requests.DepartmentImportRow row : input.departments()) {
            if (!incomingCodes.add(row.code()) || !incomingNames.add(row.name())) {
                throw ApiException.conflict("导入部门的编码或名称重复");
            }
            Document parent = row.parentCode() == null ? null : existing.get(row.parentCode());
            if (row.parentCode() != null && parent == null) throw ApiException.bad("父部门必须存在或先于子部门导入");
            Long parentId = parent == null ? null : id(parent);
            Document current = existing.get(row.code());
            if (current == null) {
                current = new Document("_id", next(DEPARTMENTS)).append("code", row.code()).append("name", row.name())
                        .append("parentId", parentId).append("managerName", row.managerName()).append("createdAt", new Date());
                mongo.insert(current, DEPARTMENTS);
                existing.put(row.code(), current);
                created++;
            } else {
                Number previouslyLinkedParent = current.get("parentId", Number.class);
                if (!Objects.equals(parentId, previouslyLinkedParent == null ? null : previouslyLinkedParent.longValue())
                        || !row.name().equals(current.getString("name"))
                        || current.get("managerName") != null && !Objects.equals(row.managerName(), current.getString("managerName"))) {
                    throw ApiException.conflict("部门编码已用于不同的现有记录: " + row.code());
                }
                mongo.updateFirst(byId(id(current)), new Update().set("managerName", row.managerName()), DEPARTMENTS);
            }
        }
        int total = input.departments().size();
        int updated = total - created;
        audit.audit(actor, "ORGANIZATION_IMPORTED", "departments", null, null,
                "新建 " + created + "，更新 " + updated + "，部门数 " + total);
        return Map.of("created", created, "updated", updated, "total", total);
    }

    public List<Map<String, Object>> applications(Collection<Long> visible) {
        return mongo.find(visible(visible).with(Sort.by("_id")), Document.class, APPLICATIONS).stream().map(row -> {
            long app = id(row);
            var view = view(row, "name", "code", "description", "owner", "enabled", "createdAt", "rateLimit");
            List<Long> permissions = authorization.permissions(app).stream().map(permission -> permission.id()).toList();
            view.put("permissionCount", permissions.size());
            view.put("roleCount", permissions.isEmpty() ? 0 : mongo.count(query(where("permissionIds").in(permissions)), "roles"));
            view.put("activeKeyCount", mongo.count(query(where("applicationId").is(app).andOperator(activeKey())), KEYS));
            return (Map<String, Object>) view;
        }).toList();
    }

    @Transactional
    public long saveUser(Long id, Requests.User input, String actor, Collection<Long> scope) {
        long target = id == null ? next(USERS) : id;
        Document existing = id == null ? null : lockedUser(id, scope);
        if (existing != null && !input.externalId().equals(existing.getString("externalId")) && authorization.isBootstrapAdministrator(target)) {
            throw ApiException.conflict("初始平台管理员的登录名不可修改");
        }
        var departments = Set.copyOf(input.departmentIds());
        if (scope != null && (departments.isEmpty() || !scope.containsAll(departments))) throw ApiException.forbidden("用户组织超出管理范围");
        authorization.lockConfiguration();
        if (!departments.isEmpty() && mongo.count(query(where("_id").in(departments)), DEPARTMENTS) != departments.size()) {
            throw ApiException.missing("所属部门不存在");
        }
        var update = new Update().set("name", input.name()).set("externalId", input.externalId()).set("email", input.email());
        if (id == null) update.setOnInsert("enabled", true).setOnInsert("createdAt", new Date());
        mongo.upsert(byId(target), update, USERS);
        mongo.remove(query(where("userId").is(target).and("departmentId").nin(departments)), MEMBERS);
        for (long department : departments) {
            Query membership = query(where("userId").is(target).and("departmentId").is(department));
            if (!mongo.exists(membership, MEMBERS)) {
                mongo.insert(new Document("_id", next(MEMBERS)).append("userId", target).append("departmentId", department), MEMBERS);
            }
        }
        if (existing != null && !input.externalId().equals(existing.getString("externalId"))) {
            identities.renameCredential(target, input.externalId());
            identities.revokeUserSessions(target);
        }
        if (existing != null && (!input.name().equals(existing.getString("name"))
                || !input.externalId().equals(existing.getString("externalId")) || !Objects.equals(input.email(), existing.getString("email")))) {
            webhooks.emitAll("user.updated", Map.of("userId", target, "externalId", input.externalId()));
        }
        audit.audit(actor, id == null ? "USER_CREATED" : "USER_UPDATED", input.externalId(), null, null);
        return target;
    }

    @Transactional
    public void userStatus(long id, boolean enabled, String actor, Collection<Long> scope) {
        Document existing = lockedUser(id, scope);
        if (!enabled) requireNotPlatformAdministrator(id);
        mongo.updateFirst(byId(id), new Update().set("enabled", enabled), USERS);
        if (!enabled) identities.revokeUserSessions(id);
        webhooks.emitAll(enabled ? "user.enabled" : "user.disabled", Map.of("userId", id, "externalId", existing.getString("externalId")));
        audit.audit(actor, enabled ? "USER_ENABLED" : "USER_DISABLED", existing.getString("externalId"), null, null);
    }

    @Transactional
    public long revokeSessions(long id, String actor, Collection<Long> scope) {
        Document user = lockedUser(id, scope);
        long revoked = mongo.count(query(where("userId").is(id).and("revokedAt").is(null).and("expiresAt").gt(new Date())), "identitySessions");
        identities.revokeUserSessions(id);
        String externalId = user.getString("externalId");
        webhooks.emitAll("user.contexts.revoked", Map.of("userId", id, "externalId", externalId));
        audit.audit(actor, "USER_CONTEXTS_REVOKED", externalId, null, null, Long.toString(revoked));
        return revoked;
    }

    @Transactional
    public void deleteUser(long id, String actor, Collection<Long> scope) {
        Document existing = lockedUser(id, scope);
        requireNotPlatformAdministrator(id);
        authorization.lockConfiguration();
        for (String collection : List.of(MEMBERS, "roleGrants", "applicationAuditScopes", "identitySessions")) {
            mongo.remove(query(where("userId").is(id)), collection);
        }
        for (String collection : List.of(USERS, "identityCredentials", "consoleOperatorScopes")) mongo.remove(byId(id), collection);
        webhooks.emitAll("user.deleted", Map.of("userId", id, "externalId", existing.getString("externalId")));
        audit.audit(actor, "USER_DELETED", existing.getString("externalId"), null, null);
    }

    @Transactional
    public void setPassword(long id, String passwordHash, String actor, Collection<Long> scope) {
        String username = lockedUser(id, scope).getString("externalId");
        identities.upsertCredential(id, username, passwordHash);
        identities.revokeUserSessions(id);
        audit.audit(actor, "USER_IDENTITY_PASSWORD_SET", username, null, null);
    }

    @Transactional
    public int setIdentityPasswords(List<Long> userIds, String passwordHash, String actor) {
        authorization.lockConfiguration();
        var ids = new HashSet<>(userIds);
        if (ids.size() != userIds.size()) throw ApiException.bad("用户 ID 不能重复");
        List<Document> users = mongo.find(query(where("_id").in(ids)).with(Sort.by("_id")), Document.class, USERS);
        if (users.size() != ids.size()) throw ApiException.missing("部分用户不存在");
        List<Long> orderedIds = users.stream().map(MongoManagementStore::id).toList();
        if (!lockUsers(orderedIds).containsAll(orderedIds)) throw ApiException.conflict("用户资料已更改，请重试");
        for (Document user : users) {
            long userId = id(user);
            identities.upsertCredential(userId, user.getString("externalId"), passwordHash);
            identities.revokeUserSessions(userId);
        }
        audit.audit(actor, "USER_IDENTITY_PASSWORDS_BULK_SET", "统一身份用户", null, null,
                "更新账号数 " + users.size());
        return users.size();
    }

    @Transactional
    public long saveDepartment(Long id, Requests.Department input, String actor) {
        authorization.lockConfiguration();
        long target = id == null ? next(DEPARTMENTS) : id;
        if (id != null) require(DEPARTMENTS, id);
        mongo.upsert(byId(target), new Update().set("name", input.name()).set("code", input.code())
                .setOnInsert("createdAt", new Date()), DEPARTMENTS);
        audit.audit(actor, id == null ? "DEPARTMENT_CREATED" : "DEPARTMENT_UPDATED", input.code(), target, null);
        return target;
    }

    @Transactional
    public void deleteDepartment(long id, String actor) {
        authorization.lockConfiguration();
        Document department = require(DEPARTMENTS, id);
        if (mongo.exists(query(where("parentId").is(id)), DEPARTMENTS) || mongo.exists(query(where("departmentId").is(id)), MEMBERS)
                || mongo.exists(query(where("departmentId").is(id)), "consoleOperatorScopes")
                || mongo.exists(query(where("departmentIds").is(id)), "applicationAuditScopes")) {
            throw ApiException.conflict("部门仍有子部门、员工或管理和审计范围引用");
        }
        mongo.remove(byId(id), DEPARTMENTS);
        audit.audit(actor, "DEPARTMENT_DELETED", department.getString("code"), id, null);
    }

    @Transactional
    public Map<String, Object> createApplication(Requests.Application input, String actor) {
        long id = saveApplication(null, input, actor);
        return Map.of("id", id, "apiKey", createKey(id, new Requests.ApiKey("初始密钥", null), actor).get("apiKey"));
    }

    @Transactional
    public long saveApplication(Long id, Requests.Application input, String actor) {
        authorization.lockConfiguration();
        long target = id == null ? next(APPLICATIONS) : id;
        if (id != null && !require(APPLICATIONS, id).getString("code").equals(input.code())) {
            throw ApiException.conflict("已接入的应用编码不可变更");
        }
        var update = new Update().set("name", input.name()).set("code", input.code())
                .set("owner", input.owner()).set("description", input.description());
        if (id == null) update.setOnInsert("createdAt", new Date()).setOnInsert("enabled", true);
        mongo.upsert(byId(target), update, APPLICATIONS);
        audit.audit(actor, id == null ? "APPLICATION_CREATED" : "APPLICATION_UPDATED", input.code(), null, target);
        return target;
    }

    @Transactional
    public void applicationStatus(long app, boolean enabled, String actor) {
        authorization.lockConfiguration();
        require(APPLICATIONS, app);
        if (!enabled && isConsole(app)) throw ApiException.conflict("控制台应用不能停用");
        mongo.updateFirst(byId(app), new Update().set("enabled", enabled), APPLICATIONS);
        webhooks.emit(app, enabled ? "application.enabled" : "application.disabled", Map.of("applicationId", app));
        audit.audit(actor, enabled ? "APPLICATION_ENABLED" : "APPLICATION_DISABLED", "应用 " + app, null, app);
    }

    @Transactional
    public void deleteApplication(long app, String actor) {
        authorization.lockConfiguration();
        Document existing = require(APPLICATIONS, app);
        if (isConsole(app) || !authorization.permissions(app).isEmpty() || !authorization.operations(app).isEmpty()
                || mongo.exists(query(where("applicationId").is(app)), "consoleOperatorScopes")
                || mongo.exists(query(where("applicationId").is(app)), "webhooks")
                || mongo.exists(query(where("applicationId").is(app)), "applicationAuditScopes")) {
            throw ApiException.conflict("应用仍在使用或包含授权配置");
        }
        mongo.remove(query(where("applicationId").is(app)), KEYS);
        mongo.remove(byId(app), APPLICATIONS);
        audit.audit(actor, "APPLICATION_DELETED", existing.getString("code"), null, app);
    }

    public int applicationRateLimit(long app, int defaultLimit) {
        Document row = require(APPLICATIONS, app);
        Number rate = row.get("rateLimit", Number.class);
        return rate == null ? defaultLimit : rate.intValue();
    }

    @Transactional
    public void setRateLimit(long app, Integer limit, String actor) {
        require(APPLICATIONS, app);
        mongo.updateFirst(byId(app), new Update().set("rateLimit", limit), APPLICATIONS);
        audit.audit(actor, "APPLICATION_RATE_LIMIT_CHANGED", "应用 " + app, null, app, limit == null ? "默认限额" : limit.toString());
    }

    public Map<String, Object> overview(long department, long app, Collection<Long> departments, Collection<Long> apps) {
        require(DEPARTMENTS, department);
        require(APPLICATIONS, app);
        var counts = directoryCounts(departments, apps);
        List<Long> members = mongo.findDistinct(query(where("departmentId").is(department)), "userId", MEMBERS, Long.class);
        var permissions = authorization.permissions(app).stream().map(permission -> permission.id()).toList();
        var roles = mongo.findDistinct(query(where("permissionIds").in(permissions)), "_id", "roles", Long.class);
        counts.put("roles", roles.size());
        counts.put("permissions", permissions.size());
        counts.put("departmentMembers", members.size());
        counts.put("members", mongo.findDistinct(query(where("userId").in(members).and("roleId").in(roles)
                .orOperator(where("expiresAt").is(null), where("expiresAt").gt(new Date()))), "userId", "roleGrants", Long.class).size());
        counts.put("activeKeys", mongo.count(query(where("applicationId").is(app).andOperator(activeKey())), KEYS));
        counts.put("auditLast24h", mongo.count(query(where("departmentId").is(department).and("applicationId").is(app)
                .and("createdAt").gte(Date.from(Instant.now().minus(1, ChronoUnit.DAYS)))), "auditEvents"));
        return counts;
    }

    public Map<String, Object> systemStatus(Collection<Long> departments, Collection<Long> apps, long latencyMillis) {
        var result = new LinkedHashMap<String, Object>();
        result.put("version", "1.0.0");
        result.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        result.put("javaVersion", System.getProperty("java.version"));
        result.put("cache", "DISABLED");
        result.put("database", "UP");
        result.put("databaseLatencyMs", latencyMillis);
        var counts = directoryCounts(departments, apps);
        counts.put("permissions", mongo.count(apps == null ? new Query() : query(where("applicationId").in(apps)), "applicationPermissions"));
        boolean platform = departments == null && apps == null;
        counts.put("roles", platform ? mongo.count(new Query(), "roles") : null);
        counts.put("assignments", platform ? mongo.count(query(new Criteria().orOperator(where("expiresAt").is(null), where("expiresAt").gt(new Date()))), "roleGrants") : null);
        result.put("counts", counts);
        result.put("pendingRequests", platform ? mongo.count(query(where("kind").is("REQUEST").and("status").is("PENDING")), "roleGovernance") : null);
        result.put("openReviews", platform ? mongo.count(query(where("kind").is("REVIEW").and("status").is("OPEN")), "roleGovernance") : null);
        result.put("expiringIn7Days", platform ? mongo.count(query(where("expiresAt").gt(new Date())
                .lte(Date.from(Instant.now().plus(7, ChronoUnit.DAYS)))), "roleGrants") : null);
        result.put("webhookBacklog", platform ? mongo.count(query(where("status").is("PENDING")), "webhookDeliveries") : null);
        result.put("audit", platform ? audit.state() : null);
        return result;
    }

    private LinkedHashMap<String, Object> directoryCounts(Collection<Long> departments, Collection<Long> apps) {
        var result = new LinkedHashMap<String, Object>();
        result.put("departments", mongo.count(visible(departments), DEPARTMENTS));
        result.put("applications", mongo.count(visible(apps), APPLICATIONS));
        result.put("enabledApplications", mongo.count(visible(apps).addCriteria(where("enabled").is(true)), APPLICATIONS));
        Query users = departments == null ? new Query() : visible(mongo.findDistinct(query(where("departmentId").in(departments)), "userId", MEMBERS, Long.class));
        result.put("users", mongo.count(users, USERS));
        result.put("enabledUsers", mongo.count(users.addCriteria(where("enabled").is(true)), USERS));
        result.put("activeContexts", 0);
        return result;
    }

    public List<Map<String, Object>> keys(long app) {
        require(APPLICATIONS, app);
        return mongo.find(query(where("applicationId").is(app)).with(Sort.by(Sort.Direction.DESC, "_id")), Document.class, KEYS)
                .stream().map(row -> (Map<String, Object>) keyView(row)).toList();
    }

    @Transactional
    public Map<String, Object> createKey(long app, Requests.ApiKey input, String actor) {
        authorization.lockConfiguration();
        require(APPLICATIONS, app);
        if (mongo.count(query(where("applicationId").is(app).andOperator(activeKey())), KEYS) >= 10) {
            throw ApiException.conflict("软件最多保留 10 个有效密钥");
        }
        Instant now = Instant.now();
        String key = Credentials.apiKey();
        Document row = new Document("_id", next(KEYS)).append("applicationId", app).append("name", input.name())
                .append("prefix", Credentials.prefix(key)).append("keyHash", Credentials.hash(key)).append("createdBy", actor)
                .append("createdAt", Date.from(now)).append("expiresAt", input.expiresInDays() == null ? null
                        : Date.from(now.plus(input.expiresInDays(), ChronoUnit.DAYS)));
        mongo.insert(row, KEYS);
        audit.audit(actor, "APPLICATION_KEY_CREATED", input.name(), null, app);
        var response = keyView(row);
        response.put("apiKey", key);
        return response;
    }

    @Transactional
    public void revokeKey(long app, long id, String actor) {
        authorization.lockConfiguration();
        Query key = query(where("_id").is(id).and("applicationId").is(app).and("revokedAt").is(null));
        if (mongo.updateFirst(key, new Update().set("revokedAt", new Date()), KEYS).getModifiedCount() == 0) {
            if (!mongo.exists(query(where("_id").is(id).and("applicationId").is(app)), KEYS)) throw ApiException.missing("密钥不存在");
            return;
        }
        audit.audit(actor, "APPLICATION_KEY_REVOKED", "密钥 " + id, null, app);
        webhooks.emit(app, "apikey.revoked", Map.of("applicationId", app, "keyId", id));
    }

    @Transactional
    public String rotateKey(long app, String actor) {
        authorization.lockConfiguration();
        require(APPLICATIONS, app);
        mongo.updateMulti(query(where("applicationId").is(app).and("revokedAt").is(null)), new Update().set("revokedAt", new Date()), KEYS);
        String result = (String) createKey(app, new Requests.ApiKey("轮换密钥", null), actor).get("apiKey");
        audit.audit(actor, "APPLICATION_KEY_ROTATED", "应用 " + app, null, app);
        webhooks.emit(app, "apikey.revoked", Map.of("applicationId", app));
        return result;
    }

    private Document lockedUser(long id, Collection<Long> scope) {
        if (lockUsers(Set.of(id)).isEmpty()) throw ApiException.missing("用户不存在");
        List<Long> departments = memberDepartments(id);
        if (scope != null && (departments.isEmpty() || !scope.containsAll(departments))) throw ApiException.forbidden("用户超出管理范围");
        return require(USERS, id);
    }

    private void requireNotPlatformAdministrator(long id) {
        if (authorization.consoleScope(id).filter(scope -> scope.kind() == com.melonhub.rbac.entity.ConsoleOperatorScope.Kind.PLATFORM).isPresent()) {
            throw ApiException.conflict("请先通过统一授权交接平台管理员权限");
        }
    }

    private boolean isConsole(long app) {
        return authorization.applicationId("melonhub-console").filter(id -> id == app).isPresent();
    }

    private Map<String, Object> userView(Document user) {
        return userView(user, memberDepartments(id(user)));
    }

    private Map<String, Object> userView(Document user, List<Long> departments) {
        var response = view(user, "name", "externalId", "email", "position", "telephone", "enabled", "createdAt");
        response.put("departmentIds", departments);
        response.put("activeDepartmentId", null);
        response.put("contextVersion", 0);
        return response;
    }

    private List<Long> memberDepartments(long id) {
        return mongo.findDistinct(query(where("userId").is(id)), "departmentId", MEMBERS, Long.class).stream().sorted().toList();
    }

    private static LinkedHashMap<String, Object> keyView(Document row) {
        var result = view(row, "name", "prefix", "createdBy", "createdAt", "lastUsedAt", "revokedAt", "expiresAt");
        Date expiry = row.getDate("expiresAt");
        result.put("status", row.get("revokedAt") != null ? "REVOKED" : expiry != null && !expiry.after(new Date()) ? "EXPIRED" : "ACTIVE");
        return result;
    }

    private static LinkedHashMap<String, Object> view(Document row, String... fields) {
        var result = new LinkedHashMap<String, Object>();
        result.put("id", id(row));
        for (String field : fields) {
            Object value = row.get(field);
            result.put(field, value instanceof Date date ? date.toInstant() : value);
        }
        return result;
    }

    private static Criteria activeKey() {
        return where("revokedAt").is(null).orOperator(where("expiresAt").is(null), where("expiresAt").gt(new Date()));
    }

    private long next(String collection) {
        Document counter = mongo.findAndModify(byId(collection), new Update().inc("value", 1),
                FindAndModifyOptions.options().returnNew(true), Document.class, COUNTERS);
        if (counter == null) throw new IllegalStateException("MongoDB management sequences are not initialized");
        return counter.get("value", Number.class).longValue();
    }

    private Document require(String collection, long id) {
        Document row = mongo.findById(id, Document.class, collection);
        if (row == null) throw ApiException.missing();
        return row;
    }

    private static Query visible(Collection<Long> ids) { return ids == null ? new Query() : query(where("_id").in(ids)); }
    private static Query byId(Object id) { return query(where("_id").is(id)); }
    private static long id(Document row) { return row.get("_id", Number.class).longValue(); }
}
