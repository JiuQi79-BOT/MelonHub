package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import java.util.List;
import java.util.stream.IntStream;

/** R2a 按外部标识导入人员与部门关系。 */
abstract class R02a_UserBulkImportIntegrationFixture extends RequirementHttpSupport {
    protected static final String PROFILE_IMPORT = USERS + "/import";
    protected static final String IDENTITY_IMPORT = ADMIN + "/identity/users/import";
    protected static final String LOGIN_PATH = "/auth/login";
    protected static final String RECORD = "-record", NEW_RECORD = "-new", BAD_RECORD = "-bad";
    protected static final String DEPT_FIRST = "sec-", DEPT_SECOND = "second-", APP_CODE = "s1-";
    protected static final String UNKNOWN_DEPT = "no-such-dept", DEPT_NAME = "教研组";
    protected static final String NAME = "原姓名", UPDATED = "新姓名", NEW_NAME = "新员工", BAD_NAME = "无部门行";
    protected static final String EMAIL = "new@example.test", UPDATED_EMAIL = "changed@example.test";
    protected static final String OPERATOR = "import-scope-", SHORT_PASSWORD = "M3lonK!t", NEW_PASSWORD = "M3lonKey!Updated";
    protected static final int MAX_ROWS = 500;

    protected Requests.IdentityUserImport identity(String username, String name, String password, List<Long> departments) {
        return new Requests.IdentityUserImport(List.of(new Requests.IdentityUserRow(name, username, password, EMAIL, departments)));
    }

    protected void identityLogin(String username, String password, int expected) throws Exception {
        exchange(post(LOGIN_PATH), new Requests.IdentityLogin(username, password, List.of(APP_CODE + suffix)), expected);
    }

    protected JsonNode findUser(String username) throws Exception {
        JsonNode page = call(get(USERS).param("keyword", username), null, OK);
        assertThat(page.path("total").asInt()).isEqualTo(1);
        return page.path("items").path(0);
    }

    protected List<Long> departments(JsonNode profile) {
        JsonNode ids = profile.required("departmentIds");
        return IntStream.range(0, ids.size()).mapToObj(i -> ids.get(i).longValue()).toList();
    }

    protected void assertResult(JsonNode result, int created, int updated, String invalid) {
        assertThat(result.path("created").asInt()).isEqualTo(created);
        assertThat(result.path("updated").asInt()).isEqualTo(updated);
        assertThat(result.path("failed")).hasSize(1);
        assertThat(result.path("failed").path(0).path("line").asInt()).isEqualTo(3);
        assertThat(result.path("failed").path(0).path("externalId").asText()).isEqualTo(invalid);
        assertThat(result.path("failed").path(0).path("error").asText()).contains(UNKNOWN_DEPT);
    }
}
