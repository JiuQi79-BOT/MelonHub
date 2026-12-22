package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** R1、R3、R4 的 HTTP 业务等价类。 */
abstract class R01_R04_OrgUserAndAppIntegrationFixture extends RequirementHttpSupport {
    protected static final String BUSINESS = "/api/v1/departments", API_KEY = "X-API-Key";
    protected static final String DEPARTMENT_IMPORT = DEPTS + "/import", KEYS = "/keys", ROTATE = "/rotate-key";
    protected static final String RATE = "/rate-limit", STATUS = "/status";
    protected static final String NAME = "新接入资源", UPDATED = "改名后的资源", OWNER = "负责人", DETAIL = "详细说明";
    protected static final String DEPT = "directory-", EDITED = "edited-", APP = "intake-", OTHER = "other-";
    protected static final String ROOT_DEPT = "root-", CHILD = "child-", ABSENT_PARENT = "no-parent";
    protected static final String ROOT_NAME = "实验中心", CHILD_NAME = "教学组", MANAGER = "实验管理员";
    protected static final String CALLBACK = "查询空闲时段", OPERATION = "listSlots", METHOD_PATH = "/slots";
    protected static final String KEY_NAME = "定期轮换", FOREIGN_KEY = "独立软件密钥";
    protected static final String EXPIRE_KEY = """
            UPDATE application_keys SET expires_at=TIMESTAMPADD(SECOND,-1,CURRENT_TIMESTAMP) WHERE id=?
            """;
    protected static final List<Integer> LIMITS = Arrays.asList(1, 100_000, 0, null);
    protected static final List<Requests.ApiKey> EXPIRING_KEYS = List.of(
            new Requests.ApiKey(KEY_NAME, 1), new Requests.ApiKey(KEY_NAME, 3650));
    protected static final int ACTIVE_KEYS_MAXIMUM = 10;
    protected static final int RATE_PROBE_ATTEMPTS = 12, RATE_REJECTED = 429;
    protected static final long INVALID_ID = 0L;
    protected static final Requests.Enabled ENABLED = new Requests.Enabled(true), DISABLED = new Requests.Enabled(false);
    protected static final Requests.ApiKey PERMANENT = new Requests.ApiKey(KEY_NAME, null);
    protected static final OperationInput CATALOG_ENTRY = new OperationInput(
            OPERATION, CALLBACK, Method.GET, METHOD_PATH, true, null);

    protected enum BadHierarchy { DUPLICATE_CODE, DUPLICATE_NAME, SELF_PARENT, CYCLE, ABSENT_PARENT, CHILD_FIRST }
    protected enum DuplicateTarget { DEPARTMENT_CREATE, DEPARTMENT_UPDATE, APP_CREATE, APP_UPDATE }
    protected enum DeleteDependency { PERMISSION, OPERATION }

    protected JsonNode createApp(String prefix) throws Exception {
        return call(post(APPS), new Requests.Application(NAME, prefix + suffix, DETAIL, OWNER), OK);
    }

    protected String appPath(long app) { return APPS + "/" + app; }

    protected JsonNode addKey(long app, Requests.ApiKey key) throws Exception {
        return call(post(appPath(app) + KEYS), key, OK);
    }

    protected JsonNode usingKey(String path, String key, int expected) throws Exception {
        return exchange(get(path).header(API_KEY, key), null, expected);
    }

    protected List<Long> ids(JsonNode array) {
        return IntStream.range(0, array.size()).mapToObj(i -> array.get(i).required("id").longValue()).toList();
    }

    protected List<String> keyStatuses(long app) throws Exception {
        JsonNode entries = view(appPath(app) + KEYS);
        return IntStream.range(0, entries.size()).mapToObj(i -> entries.get(i).required("status").asText()).toList();
    }

    protected Requests.DepartmentImportRow root() { return new Requests.DepartmentImportRow(ROOT_NAME, ROOT_DEPT + suffix, MANAGER, null); }
    protected Requests.DepartmentImportRow child() { return new Requests.DepartmentImportRow(CHILD_NAME, CHILD + suffix, null, ROOT_DEPT + suffix); }

    protected Requests.DepartmentImport hierarchy(Requests.DepartmentImportRow... rows) {
        return new Requests.DepartmentImport(List.of(rows));
    }

    protected long departmentId(String code) throws Exception {
        for (JsonNode row : view(DEPTS)) if (code.equals(row.path("code").asText())) return row.path("id").asLong();
        throw new AssertionError(code);
    }

    protected void assertImportCounts(JsonNode result, int created, int updated) {
        assertThat(result.path("created").asInt()).isEqualTo(created);
        assertThat(result.path("updated").asInt()).isEqualTo(updated);
    }
}
