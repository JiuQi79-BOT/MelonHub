package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** R1、R3、R4 的 HTTP 业务等价类。 */
class R01_R04_OrgUserAndAppIntegrationTest extends RequirementHttpSupport {
    private static final String BUSINESS = "/api/v1/departments", API_KEY = "X-API-Key";
    private static final String DEPARTMENT_IMPORT = DEPTS + "/import", KEYS = "/keys", ROTATE = "/rotate-key";
    private static final String RATE = "/rate-limit", STATUS = "/status";
    private static final String NAME = "新接入资源", UPDATED = "改名后的资源", OWNER = "负责人", DETAIL = "详细说明";
    private static final String DEPT = "directory-", EDITED = "edited-", APP = "intake-", OTHER = "other-";
    private static final String ROOT_DEPT = "root-", CHILD = "child-", ABSENT_PARENT = "no-parent";
    private static final String ROOT_NAME = "实验中心", CHILD_NAME = "教学组", MANAGER = "实验管理员";
    private static final String CALLBACK = "查询空闲时段", OPERATION = "listSlots", METHOD_PATH = "/slots";
    private static final String KEY_NAME = "定期轮换", FOREIGN_KEY = "独立软件密钥";
    private static final String EXPIRE_KEY = """
            UPDATE application_keys SET expires_at=TIMESTAMPADD(SECOND,-1,CURRENT_TIMESTAMP) WHERE id=?
            """;
    private static final List<Integer> LIMITS = Arrays.asList(1, 100_000, 0, null);
    private static final List<Requests.ApiKey> EXPIRING_KEYS = List.of(
            new Requests.ApiKey(KEY_NAME, 1), new Requests.ApiKey(KEY_NAME, 3650));
    private static final int ACTIVE_KEYS_MAXIMUM = 10;
    private static final int RATE_PROBE_ATTEMPTS = 12, RATE_REJECTED = 429;
    private static final long INVALID_ID = 0L;
    private static final Requests.Enabled ENABLED = new Requests.Enabled(true), DISABLED = new Requests.Enabled(false);
    private static final Requests.ApiKey PERMANENT = new Requests.ApiKey(KEY_NAME, null);
    private static final OperationInput CATALOG_ENTRY = new OperationInput(
            OPERATION, CALLBACK, Method.GET, METHOD_PATH, true, null);

    private enum BadHierarchy { DUPLICATE_CODE, DUPLICATE_NAME, SELF_PARENT, CYCLE, ABSENT_PARENT, CHILD_FIRST }
    private enum DuplicateTarget { DEPARTMENT_CREATE, DEPARTMENT_UPDATE, APP_CREATE, APP_UPDATE }
    private enum DeleteDependency { PERMISSION, OPERATION }

    @DisplayName("R1 部门增改与成员目录同步，并阻止删除有成员的部门")
    @Test void directoryEditsAndRenamesHaveNoRoleOrApplicationDimension() throws Exception {
        long dept = create(DEPTS, new Requests.Department(NAME, DEPT + suffix), OK);
        String path = DEPTS + "/" + dept;
        String directory = BUSINESS + "/" + dept + "/users";
        String key = createApp(APP).path("apiKey").asText();
        call(put(path), new Requests.Department(UPDATED, EDITED + suffix), OK);
        JsonNode updated = item(DEPTS, dept);
        assertThat(updated.path("name").asText()).isEqualTo(UPDATED);
        assertThat(updated.path("code").asText()).isEqualTo(EDITED + suffix);
        assertThat(updated.has("applicationId")).isFalse();
        assertThat(updated.has("roleCount")).isFalse();
        assertThat(usingKey(directory, key, OK)).isEmpty();

        call(put(USERS + "/" + user), new Requests.User(PERSON, external, "", List.of(dept)), OK);
        JsonNode member = usingKey(directory, key, OK).path(0);
        assertThat(member.path("externalId").asText()).isEqualTo(external);
        assertThat(member.has("roleIds")).isFalse();
        assertThat(member.has("activeDepartmentId")).isFalse();
        assertThat(item(DEPTS, dept).path("memberCount").asInt()).isEqualTo(1);
        call(delete(path), null, CONFLICT);

        call(put(USERS + "/" + user), new Requests.User(PERSON, external, "", List.of()), OK);
        call(delete(path), null, OK);
        assertThat(ids(view(DEPTS))).doesNotContain(dept);
        usingKey(directory, key, MISSING);
        call(delete(path), null, MISSING);
    }

    @DisplayName("R1 有部门范围的管理员阻止删除其关联的部门，并限制组织写入口")
    @Test void departmentDeletionChecksDelegatedScopeAndAdministratorDependency() throws Exception {
        String username = "dept-owner-" + suffix;
        auth.createAccount(new Requests.Account(username, null, AdminPrincipal.ADMIN, PASSWORD, true, null,
                true, null, null, AdminPrincipal.MANAGER, false, List.of(d1)), ROOT);
        String scoped = login(username);
        long other = create(DEPTS, new Requests.Department(NAME, DEPT + suffix), OK);
        assertThat(ids(exchange(get(DEPTS).header("Authorization", scoped), null, OK))).containsExactly(d1);
        call(delete(DEPTS + "/" + d1), null, CONFLICT);
        for (MockHttpServletRequestBuilder request : List.of(delete(DEPTS + "/" + d1), delete(DEPTS + "/" + other))) {
            exchange(request.header("Authorization", scoped), null, FORBIDDEN);
        }
        exchange(put(DEPTS + "/" + other).header("Authorization", scoped), new Requests.Department(UPDATED, EDITED + suffix), FORBIDDEN);
        exchange(post(DEPTS).header("Authorization", scoped), new Requests.Department(UPDATED, EDITED + suffix), FORBIDDEN);
        exchange(post(DEPARTMENT_IMPORT).header("Authorization", scoped), hierarchy(root()), FORBIDDEN);
        assertThat(item(DEPTS, other).path("name").asText()).isEqualTo(NAME);
    }

    @DisplayName("R1/R2a 父先于子的组织导入可重放，稳定关系且不创建授权")
    @Test void hierarchyReimportDoesNotCreateOrInheritGrants() throws Exception {
        var rows = hierarchy(root(), child());
        JsonNode grantsBefore = view(grants());
        assertImportCounts(call(post(DEPARTMENT_IMPORT), rows, OK), 2, 0);
        long rootId = departmentId(root().code());
        long childId = departmentId(child().code());
        assertImportCounts(call(post(DEPARTMENT_IMPORT), rows, OK), 0, 2);
        assertThat(departmentId(root().code())).isEqualTo(rootId);
        assertThat(departmentId(child().code())).isEqualTo(childId);
        assertThat(db.queryForObject("SELECT parent_id FROM departments WHERE id=?", Long.class, childId)).isEqualTo(rootId);
        assertThat(db.queryForObject("SELECT manager_name FROM departments WHERE id=?", String.class, rootId)).isEqualTo(MANAGER);
        assertThat(view(grants())).isEqualTo(grantsBefore);

        call(post(DEPARTMENT_IMPORT), hierarchy(new Requests.DepartmentImportRow(UPDATED, child().code(), null, root().code())), CONFLICT);
        call(delete(DEPTS + "/" + rootId), null, CONFLICT);
    }

    @DisplayName("R1 拒绝冲突、环和顺序无效的部门导入")
    @ParameterizedTest
    @EnumSource(BadHierarchy.class)
    void conflictingAndCyclicDepartmentsCannotBeImported(BadHierarchy test) throws Exception {
        var input = switch (test) {
            case DUPLICATE_CODE -> hierarchy(root(), new Requests.DepartmentImportRow(CHILD_NAME, root().code(), null, null));
            case DUPLICATE_NAME -> hierarchy(root(), new Requests.DepartmentImportRow(ROOT_NAME, child().code(), null, null));
            case SELF_PARENT -> hierarchy(new Requests.DepartmentImportRow(ROOT_NAME, root().code(), null, root().code()));
            case CYCLE -> hierarchy(child(), new Requests.DepartmentImportRow(ROOT_NAME, root().code(), null, child().code()));
            case ABSENT_PARENT -> hierarchy(new Requests.DepartmentImportRow(CHILD_NAME, child().code(), null, ABSENT_PARENT));
            case CHILD_FIRST -> hierarchy(child(), root());
        };
        JsonNode before = view(DEPTS);
        call(post(DEPARTMENT_IMPORT), input, test == BadHierarchy.ABSENT_PARENT || test == BadHierarchy.CHILD_FIRST ? BAD : CONFLICT);
        assertThat(view(DEPTS)).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(DuplicateTarget.class)
    @DisplayName("R1/R3 创建与修改均拒绝重复编码")
    void duplicateCodesAreRejected(DuplicateTarget test) throws Exception {
        if (test == DuplicateTarget.DEPARTMENT_CREATE || test == DuplicateTarget.DEPARTMENT_UPDATE) {
            create(DEPTS, new Requests.Department(NAME, DEPT + suffix), OK);
            var duplicate = new Requests.Department(UPDATED, DEPT + suffix);
            call(test == DuplicateTarget.DEPARTMENT_CREATE ? post(DEPTS) : put(DEPTS + "/" + d1), duplicate, CONFLICT);
        } else {
            createApp(APP);
            var duplicate = new Requests.Application(UPDATED, APP + suffix, DETAIL, OWNER);
            call(test == DuplicateTarget.APP_CREATE ? post(APPS) : put(APPS + "/" + a1), duplicate, CONFLICT);
        }
    }

    @DisplayName("R3 新应用生成一次性密钥，资料、限额及启停只作用于对应应用")
    @Test void applicationLifecycleKeepsItsOwnKeysAndIndependentLimits() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        String key = created.path("apiKey").asText();
        assertThat(key).isNotBlank();
        assertThat(item(appPath(app) + KEYS, created.path("keyId").asLong()).has("apiKey")).isFalse();
        JsonNode sibling = createApp(OTHER);
        long otherApp = sibling.path("id").asLong();
        String otherKey = sibling.path("apiKey").asText();
        String appPath = appPath(app);
        call(put(appPath), new Requests.Application(UPDATED, EDITED + suffix, DETAIL, OWNER), OK);
        JsonNode row = item(APPS, app);
        assertThat(row.path("name").asText()).isEqualTo(UPDATED);
        assertThat(row.path("code").asText()).isEqualTo(EDITED + suffix);
        assertThat(row.path("description").asText()).isEqualTo(DETAIL);
        assertThat(row.path("owner").asText()).isEqualTo(OWNER);
        for (Integer limit : LIMITS) {
            call(put(appPath + RATE), new Requests.RateLimitUpdate(limit), OK);
            JsonNode saved = item(APPS, app).required("rateLimit");
            if (limit == null) assertThat(saved.isNull()).isTrue();
            else assertThat(saved.intValue()).isEqualTo(limit);
            assertThat(item(APPS, otherApp).required("rateLimit").isNull()).isTrue();
        }

        call(patch(appPath + STATUS), DISABLED, OK);
        assertThat(item(APPS, app).path("enabled").asBoolean()).isFalse();
        usingKey(BUSINESS, key, UNAUTHORIZED);
        usingKey(BUSINESS, otherKey, OK);
        call(patch(appPath + STATUS), ENABLED, OK);
        assertThat(item(APPS, app).path("enabled").asBoolean()).isTrue();
        usingKey(BUSINESS, key, OK);
        call(delete(appPath), null, OK);
        assertThat(ids(view(APPS))).doesNotContain(app);
        usingKey(BUSINESS, key, UNAUTHORIZED);
        usingKey(BUSINESS, otherKey, OK);
    }

    @DisplayName("R3 应用分别被权限树和 API 目录阻止删除，解除关联后可删除")
    @ParameterizedTest
    @EnumSource(DeleteDependency.class)
    void applicationWithDependenciesCannotBeDeleted(DeleteDependency dependency) throws Exception {
        String ownerPath;
        long id;
        if (dependency == DeleteDependency.PERMISSION) {
            ownerPath = nodes(a1);
            id = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        } else {
            ownerPath = catalog(a1);
            id = create(ownerPath, CATALOG_ENTRY, CREATED);
        }
        call(delete(appPath(a1)), null, CONFLICT);
        assertThat(item(APPS, a1).path("id").asLong()).isEqualTo(a1);
        call(delete(ownerPath + "/" + id), null, EMPTY);
        call(delete(appPath(a1)), null, OK);
    }

    @DisplayName("R3 应用速率达到下限后拒绝超额请求，其他应用的零限额持续接受")
    @Test void requestLimitIsEnforcedPerApplication() throws Exception {
        JsonNode limited = createApp(APP);
        JsonNode unrestricted = createApp(OTHER);
        call(put(appPath(limited.path("id").asLong()) + RATE), new Requests.RateLimitUpdate(1), OK);
        call(put(appPath(unrestricted.path("id").asLong()) + RATE), new Requests.RateLimitUpdate(0), OK);
        String limitedKey = limited.path("apiKey").asText();
        String unrestrictedKey = unrestricted.path("apiKey").asText();
        usingKey(BUSINESS, limitedKey, OK);
        boolean rejected = false;
        for (int attempt = 0; attempt < RATE_PROBE_ATTEMPTS; attempt++) {
            var response = mvc.perform(get(BUSINESS).header(API_KEY, limitedKey)).andReturn().getResponse();
            assertThat(response.getStatus()).isIn(OK, RATE_REJECTED);
            if (response.getStatus() == RATE_REJECTED) {
                assertThat(mapper.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("RATE_LIMITED");
                rejected = true;
            }
            usingKey(BUSINESS, unrestrictedKey, OK);
        }
        assertThat(rejected).isTrue();
    }

    @DisplayName("R3/R4 受限应用管理员可维护本应用，但不能登记应用或更改范围外应用")
    @Test void applicationChangesAreRestrictedToTheManagedApplication() throws Exception {
        String scoped = login(account(AdminPrincipal.ADMIN, List.of(a1)));
        var details = new Requests.Application(UPDATED, EDITED + suffix, DETAIL, OWNER);
        assertThat(ids(exchange(get(APPS).header("Authorization", scoped), null, OK))).containsExactly(a1);
        exchange(put(appPath(a1)).header("Authorization", scoped), details, OK);
        exchange(put(appPath(a1) + RATE).header("Authorization", scoped), new Requests.RateLimitUpdate(LIMITS.get(0)), OK);
        exchange(post(APPS).header("Authorization", scoped), details, FORBIDDEN);
        exchange(put(appPath(a2)).header("Authorization", scoped), details, FORBIDDEN);
        exchange(patch(appPath(a2) + STATUS).header("Authorization", scoped), DISABLED, FORBIDDEN);
        exchange(delete(appPath(a2)).header("Authorization", scoped), null, FORBIDDEN);
        exchange(get(appPath(a2) + KEYS).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(appPath(a2) + KEYS).header("Authorization", scoped), PERMANENT, FORBIDDEN);
        exchange(delete(appPath(a2) + KEYS + "/" + UNKNOWN).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(appPath(a2) + ROTATE).header("Authorization", scoped), null, FORBIDDEN);
        exchange(put(appPath(a2) + RATE).header("Authorization", scoped), new Requests.RateLimitUpdate(LIMITS.get(0)), FORBIDDEN);
        assertThat(item(APPS, a2).required("rateLimit").isNull()).isTrue();
    }

    @DisplayName("R4 控制台会话与业务 API Key 严格隔离")
    @Test void adminAndBusinessEndpointsRequireDistinctCredentials() throws Exception {
        String key = createApp(APP).path("apiKey").asText();
        exchange(get(USERS), null, UNAUTHORIZED);
        exchange(get(USERS).header(API_KEY, key), null, UNAUTHORIZED);
        call(get(BUSINESS), null, UNAUTHORIZED);
        usingKey(BUSINESS, key, OK);
    }

    @DisplayName("R4 轮换吊销本应用全部旧密钥，并保留其他应用密钥")
    @Test void keyRotationRejectsOldKeyImmediately() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        String second = addKey(app, PERMANENT).path("apiKey").asText();
        String other = addKey(a2, new Requests.ApiKey(FOREIGN_KEY, null)).path("apiKey").asText();
        String fresh = call(post(appPath(app) + ROTATE), null, OK).path("apiKey").asText();
        usingKey(BUSINESS, created.path("apiKey").asText(), UNAUTHORIZED);
        usingKey(BUSINESS, second, UNAUTHORIZED);
        usingKey(BUSINESS, fresh, OK);
        usingKey(BUSINESS, other, OK);
        assertThat(keyStatuses(app)).containsExactlyInAnyOrder("ACTIVE", "REVOKED", "REVOKED");
    }

    @DisplayName("R4 密钥可独立过期、吊销，应用间不能互相吊销")
    @Test void applicationsCanHoldSeveralKeysWithExpiryAndRevocation() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        long defaultId = created.path("keyId").asLong();
        String first = created.path("apiKey").asText();
        for (Requests.ApiKey request : EXPIRING_KEYS) {
            JsonNode key = addKey(app, request);
            assertThat(key.required("expiresAt").asText()).isNotBlank();
            usingKey(BUSINESS, key.path("apiKey").asText(), OK);
            db.update(EXPIRE_KEY, key.path("id").asLong());
            usingKey(BUSINESS, key.path("apiKey").asText(), UNAUTHORIZED);
        }
        call(delete(appPath(a2) + KEYS + "/" + defaultId), null, MISSING);
        usingKey(BUSINESS, first, OK);
        String path = appPath(app) + KEYS + "/" + defaultId;
        call(delete(path), null, OK);
        call(delete(path), null, CONFLICT);
        usingKey(BUSINESS, first, UNAUTHORIZED);
        assertThat(keyStatuses(app)).containsExactlyInAnyOrder("EXPIRED", "EXPIRED", "REVOKED");
    }

    @DisplayName("R4 默认密钥计入十个有效密钥上限，吊销及到期均释放名额")
    @Test void keyCapacityCountsOnlyActiveKeys() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        long expiring = addKey(app, EXPIRING_KEYS.get(0)).path("id").asLong();
        for (int count = 2; count < ACTIVE_KEYS_MAXIMUM; count++) addKey(app, PERMANENT);
        String keys = appPath(app) + KEYS;
        assertThat(keyStatuses(app)).hasSize(ACTIVE_KEYS_MAXIMUM).containsOnly("ACTIVE");
        call(post(keys), PERMANENT, CONFLICT);
        call(delete(keys + "/" + created.path("keyId").asLong()), null, OK);
        addKey(app, PERMANENT);
        call(post(keys), PERMANENT, CONFLICT);
        db.update(EXPIRE_KEY, expiring);
        addKey(app, PERMANENT);
        assertThat(keyStatuses(app).stream().filter("ACTIVE"::equals).count()).isEqualTo(ACTIVE_KEYS_MAXIMUM);
        call(post(keys), PERMANENT, CONFLICT);
    }

    @DisplayName("R1/R3/R4 路径边界和不存在的资源不会创建记录")
    @Test void missingTargetsRejectMutationsBeforeSideEffects() throws Exception {
        for (long id : List.of(INVALID_ID, UNKNOWN)) {
            call(put(DEPTS + "/" + id), new Requests.Department(UPDATED, EDITED + suffix), MISSING);
            call(delete(DEPTS + "/" + id), null, MISSING);
            String app = appPath(id);
            call(put(app), new Requests.Application(UPDATED, EDITED + suffix, DETAIL, OWNER), MISSING);
            call(patch(app + STATUS), DISABLED, MISSING);
            call(put(app + RATE), new Requests.RateLimitUpdate(LIMITS.get(0)), MISSING);
            call(delete(app), null, MISSING);
            call(get(app + KEYS), null, MISSING);
            call(post(app + KEYS), PERMANENT, MISSING);
            call(delete(app + KEYS + "/" + id), null, MISSING);
            call(post(app + ROTATE), null, MISSING);
        }
    }

    private JsonNode createApp(String prefix) throws Exception {
        return call(post(APPS), new Requests.Application(NAME, prefix + suffix, DETAIL, OWNER), OK);
    }

    private String appPath(long app) { return APPS + "/" + app; }

    private JsonNode addKey(long app, Requests.ApiKey key) throws Exception {
        return call(post(appPath(app) + KEYS), key, OK);
    }

    private JsonNode usingKey(String path, String key, int expected) throws Exception {
        return exchange(get(path).header(API_KEY, key), null, expected);
    }

    private List<Long> ids(JsonNode array) {
        return IntStream.range(0, array.size()).mapToObj(i -> array.get(i).required("id").longValue()).toList();
    }

    private List<String> keyStatuses(long app) throws Exception {
        JsonNode entries = view(appPath(app) + KEYS);
        return IntStream.range(0, entries.size()).mapToObj(i -> entries.get(i).required("status").asText()).toList();
    }

    private Requests.DepartmentImportRow root() { return new Requests.DepartmentImportRow(ROOT_NAME, ROOT_DEPT + suffix, MANAGER, null); }
    private Requests.DepartmentImportRow child() { return new Requests.DepartmentImportRow(CHILD_NAME, CHILD + suffix, null, ROOT_DEPT + suffix); }

    private Requests.DepartmentImport hierarchy(Requests.DepartmentImportRow... rows) {
        return new Requests.DepartmentImport(List.of(rows));
    }

    private long departmentId(String code) throws Exception {
        for (JsonNode row : view(DEPTS)) if (code.equals(row.path("code").asText())) return row.path("id").asLong();
        throw new AssertionError(code);
    }

    private void assertImportCounts(JsonNode result, int created, int updated) {
        assertThat(result.path("created").asInt()).isEqualTo(created);
        assertThat(result.path("updated").asInt()).isEqualTo(updated);
    }
}
