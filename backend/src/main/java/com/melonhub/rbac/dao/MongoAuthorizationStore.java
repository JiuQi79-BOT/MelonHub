package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceStatus;
import com.melonhub.rbac.entity.ApplicationApi;
import com.melonhub.rbac.entity.ApplicationPermission;
import com.melonhub.rbac.entity.ConsoleOperatorScope;
import com.melonhub.rbac.entity.GlobalRole;
import com.melonhub.rbac.entity.GlobalRoleGovernance;
import com.melonhub.rbac.entity.GlobalRoleGrant;
import com.melonhub.rbac.exception.ApiException;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.BasicQuery;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** MongoDB 统一授权仓库。写入沿用授权服务的事务和配置锁边界。 */
public class MongoAuthorizationStore implements AuthorizationStore {
    public static final String SUPER_ADMIN_ROLE = "platform.superadmin";
    private static final String APPLICATIONS = "applications";
    private static final String USERS = "users";
    private static final String PERMISSIONS = "applicationPermissions";
    private static final String ROLES = "roles";
    private static final String GRANTS = "roleGrants";
    private static final String CASES = "roleGovernance";
    private static final String OPERATIONS = "applicationApis";
    private static final String SCOPES = "consoleOperatorScopes";
    private static final String AUDIT_SCOPES = "applicationAuditScopes";
    private static final String SEQUENCES = "authorizationSequences";
    private static final String CONFIGURATION = "configuration";

    private final MongoTemplate mongo;
    private final String bootstrapUsername;

    public MongoAuthorizationStore(MongoTemplate mongo) {
        this(mongo, "admin");
    }

    public MongoAuthorizationStore(MongoTemplate mongo, String bootstrapUsername) {
        this.mongo = mongo;
        this.bootstrapUsername = bootstrapUsername;
    }

    /** 在接入业务服务前创建索引并使新记录的数值主键接续已导入数据。 */
    public void initialize() {
        index(PERMISSIONS, true, "applicationId", "code");
        mongo.indexOps(PERMISSIONS).createIndex(new Index().on("applicationId", Sort.Direction.ASC).unique()
                .partial(PartialIndexFilter.of(where("kind").is("LOGIN"))).named("one_login_per_application"));
        index(ROLES, true, "code");
        index(GRANTS, true, "userId", "roleId");
        index(GRANTS, true, "grantId");
        index(GRANTS, false, "roleId");
        index(OPERATIONS, true, "applicationId", "code");
        index(OPERATIONS, true, "applicationId", "method", "routeKey");
        index(CASES, false, "status", "_id");
        mongo.indexOps(CASES).createIndex(new Index().on("kind", Sort.Direction.ASC).on("userId", Sort.Direction.ASC)
                .on("roleId", Sort.Direction.ASC).unique().partial(PartialIndexFilter.of(where("openSlot").is(true)))
                .named("one_open_case_per_user_role"));
        for (String collection : List.of(SCOPES, AUDIT_SCOPES)) {
            if (!mongo.collectionExists(collection)) mongo.createCollection(collection);
        }
        for (String collection : List.of(PERMISSIONS, ROLES, GRANTS, CASES, OPERATIONS)) {
            Document last = mongo.findOne(new Query().with(Sort.by(Sort.Direction.DESC, "_id")).limit(1), Document.class, collection);
            long lastId = last == null ? 0 : id(last);
            mongo.upsert(byId(collection), new Update().max("value", lastId), SEQUENCES);
        }
        mongo.upsert(byId(CONFIGURATION), new Update().setOnInsert("value", 0), SEQUENCES);
    }

    @Override
    public void lockConfiguration() {
        requireTransaction();
        increment(CONFIGURATION);
    }

    @Override
    public Optional<ConsoleOperatorScope> consoleScope(long userId) {
        Document row = mongo.findOne(byId(userId), Document.class, SCOPES);
        return Optional.ofNullable(row).map(scope -> new ConsoleOperatorScope(userId,
                ConsoleOperatorScope.Kind.valueOf(scope.getString("kind")), nullableNumber(scope, "departmentId"),
                nullableNumber(scope, "applicationId")));
    }

    @Override
    public void saveConsoleScope(long userId, ConsoleOperatorScope.Kind kind, Long department, Long application) {
        requireTransaction();
        if (kind != ConsoleOperatorScope.Kind.PLATFORM && isBootstrapAdministrator(userId)) {
            throw ApiException.conflict("初始平台管理员必须保有平台管理范围");
        }
        mongo.upsert(byId(userId), new Update().set("kind", kind.name()).set("departmentId", department)
                .set("applicationId", application), SCOPES);
    }

    @Override
    public List<Long> auditDepartments(long userId, long applicationId) {
        Document row = mongo.findOne(byId(auditScopeId(userId, applicationId)), Document.class, AUDIT_SCOPES);
        return row == null ? List.of() : row.getList("departmentIds", Number.class).stream()
                .map(Number::longValue).sorted().toList();
    }

    @Override
    public void saveAuditDepartments(long userId, long applicationId, Set<Long> departments) {
        requireTransaction();
        Query scope = byId(auditScopeId(userId, applicationId));
        if (departments.isEmpty()) mongo.remove(scope, AUDIT_SCOPES);
        else mongo.upsert(scope, new Update().set("userId", userId).set("applicationId", applicationId)
                .set("departmentIds", departments.stream().sorted().toList()), AUDIT_SCOPES);
    }

    @Override
    public List<ApplicationPermission> permissions(long applicationId) {
        return mongo.find(query(where("applicationId").is(applicationId)).with(Sort.by("sortOrder", "_id")),
                ApplicationPermission.class, PERMISSIONS);
    }

    @Override
    public List<ApplicationPermission> permissions(Set<Long> ids) {
        return ids.isEmpty() ? List.of() : mongo.find(query(where("_id").in(ids)), ApplicationPermission.class, PERMISSIONS);
    }

    @Override
    public Optional<ApplicationPermission> permission(long applicationId, String code) {
        return Optional.ofNullable(mongo.findOne(query(where("applicationId").is(applicationId).and("code").is(code)),
                ApplicationPermission.class, PERMISSIONS));
    }

    @Override
    public List<GlobalRole> roles() {
        return mongo.find(new Query().with(Sort.by("code")), GlobalRole.class, ROLES);
    }

    @Override
    public Optional<GlobalRole> role(long roleId) {
        return Optional.ofNullable(mongo.findById(roleId, GlobalRole.class, ROLES));
    }

    @Override
    public List<GlobalRoleGrant> grants(long userId) {
        return mongo.find(query(where("userId").is(userId)).with(Sort.by("roleId")), GlobalRoleGrant.class, GRANTS);
    }

    @Override
    public Optional<GlobalRoleGrant> grant(long userId, long roleId) {
        return Optional.ofNullable(mongo.findOne(query(where("userId").is(userId).and("roleId").is(roleId)),
                GlobalRoleGrant.class, GRANTS));
    }

    @Override
    public Map<Long, Set<Long>> activeRoleIds(Set<Long> userIds) {
        if (userIds.isEmpty()) return Map.of();
        Query userQuery = query(where("_id").in(userIds).and("enabled").is(true));
        userQuery.fields().include("_id");
        List<Long> enabledUsers = mongo.find(userQuery, Document.class, USERS).stream().map(MongoAuthorizationStore::id).toList();
        if (enabledUsers.isEmpty()) return Map.of();

        Map<Long, Set<Long>> result = new HashMap<>();
        Query grants = query(where("userId").in(enabledUsers).andOperator(activeAt(Instant.now())));
        grants.fields().include("userId", "roleId");
        for (Document row : mongo.find(grants, Document.class, GRANTS)) {
            result.computeIfAbsent(nullableNumber(row, "userId"), key -> new HashSet<>()).add(nullableNumber(row, "roleId"));
        }
        return result;
    }

    @Override
    public List<ActiveGrant> activeGrants(long userId, Instant now) {
        if (!mongo.exists(query(where("_id").is(userId).and("enabled").is(true)), USERS)) return List.of();
        return mongo.find(query(where("userId").is(userId).andOperator(activeAt(now))), GlobalRoleGrant.class, GRANTS)
                .stream().map(grant -> new ActiveGrant(grant.roleId(), grant.expiresAt())).toList();
    }

    @Override
    public Optional<GlobalRoleGovernance> governanceCase(long id, boolean lock) {
        if (lock) requireTransaction();
        return Optional.ofNullable(mongo.findById(id, GlobalRoleGovernance.class, CASES));
    }

    @Override
    public GovernancePage governanceCases(GovernanceStatus status, Set<Long> applications, int page, int size) {
        if (applications != null && applications.isEmpty()) return new GovernancePage(List.of(), 0);
        Document filter = new Document();
        if (status != null) filter.put("status", status.name());
        if (applications != null) {
            filter.put("applicationIds", new Document("$not",
                    new Document("$elemMatch", new Document("$nin", List.copyOf(applications)))));
        }
        Query query = new BasicQuery(filter);
        long total = mongo.count(query, CASES);
        query.with(Sort.by(Sort.Direction.DESC, "_id")).skip((long) (page - 1) * size).limit(size);
        return new GovernancePage(mongo.find(query, GlobalRoleGovernance.class, CASES), total);
    }

    @Override
    public boolean applicationEnabled(long applicationId) {
        return mongo.exists(query(where("_id").is(applicationId).and("enabled").is(true)), APPLICATIONS);
    }

    @Override
    public Optional<Long> applicationId(String code) {
        return Optional.ofNullable(mongo.findOne(query(where("code").is(code)), Document.class, APPLICATIONS))
                .map(MongoAuthorizationStore::id);
    }

    @Override
    public List<ApplicationApi> operations(long app) {
        return mongo.find(query(where("applicationId").is(app)).with(Sort.by("code")), ApplicationApi.class, OPERATIONS);
    }

    @Override
    public Optional<ApplicationApi> operation(long app, long id) {
        return Optional.ofNullable(mongo.findOne(query(where("applicationId").is(app).and("_id").is(id)),
                ApplicationApi.class, OPERATIONS));
    }

    @Override
    public Optional<ApplicationApi> operation(long app, String code) {
        return Optional.ofNullable(mongo.findOne(query(where("applicationId").is(app).and("code").is(code)),
                ApplicationApi.class, OPERATIONS));
    }

    @Override
    public void save(Object entity, boolean created) {
        requireTransaction();
        if (!created && entity instanceof ApplicationPermission permission && permission.applicationId() == consoleApplication()
                && mongo.exists(query(where("code").is(SUPER_ADMIN_ROLE).and("permissionIds").is(permission.id())), ROLES)) {
            throw ApiException.conflict("初始平台管理员的内置权限不可修改");
        }
        if (!created && entity instanceof GlobalRole role && mongo.exists(query(where("_id").is(role.id()).and("code").is(SUPER_ADMIN_ROLE)), ROLES)) {
            throw ApiException.conflict("初始平台管理员的内置角色不可修改");
        }
        if (entity instanceof GlobalRoleGrant grant && grant.expiresAt() != null && isProtectedGrant(grant)) {
            throw ApiException.conflict("初始平台管理员的角色不能设置到期时间");
        }
        String collection = collection(entity);
        var persistent = mongo.getConverter().getMappingContext().getRequiredPersistentEntity(entity.getClass());
        var properties = persistent.getPropertyAccessor(entity);
        if (created) {
            properties.setProperty(persistent.getRequiredIdProperty(), increment(collection));
            mongo.insert(entity, collection);
        } else if (entity instanceof ApplicationApi api) {
            Document fields = new Document();
            mongo.getConverter().write(api, fields);
            fields.remove("_id");
            fields.remove("_class");
            long nextVersion = api.version() + 1;
            fields.put("version", nextVersion);
            Update update = new Update();
            fields.forEach(update::set);
            update.set("authorityCode", api.authorityCode());
            Query match = query(where("_id").is(api.id()).and("version").is(api.version()));
            if (mongo.updateFirst(match, update, OPERATIONS).getMatchedCount() != 1) {
                throw ApiException.conflict("API 配置已更改，请重新读取");
            }
            properties.setProperty(persistent.getRequiredPersistentProperty("version"), nextVersion);
        } else {
            mongo.save(entity, collection);
        }
    }

    @Override
    public void saveNewBatch(List<?> entities) {
        for (Object entity : entities) save(entity, true);
    }

    @Override
    public void delete(Object entity) {
        requireTransaction();
        if (entity instanceof ApplicationPermission permission) {
            long id = permission.id();
            if (mongo.exists(query(where("parentId").is(id)), PERMISSIONS)
                    || mongo.exists(query(where("permissionIds").is(id)), ROLES)
                    || mongo.exists(query(where("permissionIds").is(id)), OPERATIONS)) {
                throw ApiException.conflict("权限仍被子节点、角色或 API 使用");
            }
        } else if (entity instanceof GlobalRole role) {
            if (SUPER_ADMIN_ROLE.equals(role.code())) throw ApiException.conflict("初始平台管理员的内置角色不可删除");
            if (mongo.exists(query(where("parentIds").is(role.id())), ROLES)) {
                throw ApiException.conflict("角色仍被其他角色继承");
            }
            mongo.remove(query(where("roleId").is(role.id())), GRANTS);
        } else if (entity instanceof GlobalRoleGrant grant && isProtectedGrant(grant)) {
            throw ApiException.conflict("初始平台管理员的角色不可撤回");
        }
        mongo.remove(entity, collection(entity));
    }

    private long consoleApplication() {
        return applicationId("melonhub-console").orElse(-1L);
    }

    private boolean isProtectedGrant(GlobalRoleGrant grant) {
        return isBootstrapAdministrator(grant.userId())
                && mongo.exists(query(where("_id").is(grant.roleId()).and("code").is(SUPER_ADMIN_ROLE)), ROLES);
    }

    boolean isBootstrapAdministrator(long userId) {
        return mongo.exists(query(where("_id").is(userId).and("externalId").is(bootstrapUsername)), USERS);
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.hasResource(mongo.getMongoDatabaseFactory())) {
            throw new IllegalStateException("MongoDB authorization writes require a MongoDB transaction");
        }
    }

    private long increment(String sequence) {
        Document document = mongo.findAndModify(byId(sequence), new Update().inc("value", 1),
                FindAndModifyOptions.options().returnNew(true), Document.class, SEQUENCES);
        if (document == null) throw new IllegalStateException("MongoDB authorization sequences have not been initialized");
        return nullableNumber(document, "value");
    }

    private static String collection(Object entity) {
        if (entity instanceof GlobalRole) return ROLES;
        if (entity instanceof GlobalRoleGrant) return GRANTS;
        if (entity instanceof GlobalRoleGovernance) return CASES;
        if (entity instanceof ApplicationPermission) return PERMISSIONS;
        if (entity instanceof ApplicationApi) return OPERATIONS;
        throw new IllegalArgumentException("Unknown authorization entity");
    }

    private static Criteria activeAt(Instant now) {
        return new Criteria().orOperator(where("expiresAt").is(null), where("expiresAt").gt(Date.from(now)));
    }

    private static Query byId(Object id) { return query(where("_id").is(id)); }

    private static String auditScopeId(long userId, long applicationId) { return userId + ":" + applicationId; }

    private static long id(Document document) { return nullableNumber(document, "_id"); }

    private static Long nullableNumber(Document document, String field) {
        Number number = document.get(field, Number.class);
        return number == null ? null : number.longValue();
    }

    private void index(String collection, boolean unique, String... fields) {
        Index index = new Index();
        for (String field : fields) index.on(field, Sort.Direction.ASC);
        mongo.indexOps(collection).createIndex(unique ? index.unique() : index);
    }
}
