package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R2a 按外部标识导入人员与部门关系。 */
class R02a_UserBulkImportIntegrationTest extends RequirementHttpSupport {
    private static final String PROFILE_IMPORT = USERS + "/import";
    private static final String IDENTITY_IMPORT = ADMIN + "/identity/users/import";
    private static final String LOGIN_PATH = "/auth/login";
    private static final String RECORD = "-record", NEW_RECORD = "-new", BAD_RECORD = "-bad";
    private static final String DEPT_FIRST = "sec-", DEPT_SECOND = "second-", APP_CODE = "s1-";
    private static final String UNKNOWN_DEPT = "no-such-dept", DEPT_NAME = "教研组";
    private static final String NAME = "原姓名", UPDATED = "新姓名", NEW_NAME = "新员工", BAD_NAME = "无部门行";
    private static final String EMAIL = "new@example.test", UPDATED_EMAIL = "changed@example.test";
    private static final String OPERATOR = "import-scope-", SHORT_PASSWORD = "M3lonK!t", NEW_PASSWORD = "M3lonKey!Updated";
    private static final int MAX_ROWS = 500;

    @DisplayName("R2a 混合新建、更新与失败行，重放保留用户主键、组织关系及授权")
    @Test void bulkImportCreatesUpdatesAndReportsRowErrors() throws Exception {
        String existing = external + RECORD;
        String added = external + NEW_RECORD;
        String invalid = external + BAD_RECORD;
        long other = create(DEPTS, new Requests.Department(DEPT_NAME, DEPT_SECOND + suffix), OK);
        user = create(USERS, new Requests.UserCreate(NAME, existing, EMAIL, List.of(d1), null), OK);
        long role = role(ROLE, NONE, NONE);
        call(put(grant(role)), Map.of(), OK);
        var rows = new Requests.UserImport(List.of(
                new Requests.UserImportRow(NEW_NAME, added, EMAIL, List.of(DEPT_FIRST + suffix, DEPT_SECOND + suffix)),
                new Requests.UserImportRow(UPDATED, existing, UPDATED_EMAIL, List.of(DEPT_SECOND + suffix)),
                new Requests.UserImportRow(BAD_NAME, invalid, "", List.of(UNKNOWN_DEPT))));
        JsonNode first = call(post(PROFILE_IMPORT), rows, OK);
        assertResult(first, 1, 1, invalid);
        JsonNode profile = findUser(added);
        assertThat(profile.path("name").asText()).isEqualTo(NEW_NAME);
        assertThat(departments(profile)).containsExactlyInAnyOrder(d1, other);

        JsonNode replay = call(post(PROFILE_IMPORT), rows, OK);
        assertResult(replay, 0, 2, invalid);
        assertThat(findUser(added).path("id")).isEqualTo(profile.path("id"));
        JsonNode changed = findUser(existing);
        assertThat(changed.path("id").asLong()).isEqualTo(user);
        assertThat(changed.path("name").asText()).isEqualTo(UPDATED);
        assertThat(changed.path("email").asText()).isEqualTo(UPDATED_EMAIL);
        assertThat(departments(changed)).containsExactlyInAnyOrder(d1, other);
        assertThat(call(get(USERS).param("keyword", invalid), null, OK).path("items")).isEmpty();
        assertGrants(role);
    }

    @DisplayName("R2a 批量导入接受最大行数，重复外部标识只创建一个用户")
    @Test void maximumProfileBatchMaintainsOneIdentityPerExternalId() throws Exception {
        var row = new Requests.UserImportRow(NAME, external + NEW_RECORD, null, List.of());
        var rows = new Requests.UserImport(Collections.nCopies(MAX_ROWS, row));
        JsonNode first = call(post(PROFILE_IMPORT), rows, OK);
        assertThat(first.path("created").asInt()).isEqualTo(1);
        assertThat(first.path("updated").asInt()).isEqualTo(MAX_ROWS - 1);
        assertThat(first.path("failed")).isEmpty();
        assertThat(findUser(row.externalId()).path("departmentIds")).isEmpty();
    }

    @DisplayName("R2a 只有全量组织管理员可以调用两个用户导入入口")
    @Test void departmentScopeCannotImportProfilesOrCredentials() throws Exception {
        String scoped = OPERATOR + suffix;
        auth.createAccount(new Requests.Account(scoped, null, AdminPrincipal.ADMIN, PASSWORD, true, null,
                true, null, null, AdminPrincipal.MANAGER, false, List.of(d1)), ROOT);
        String token = login(scoped);
        var row = new Requests.UserImportRow(NAME, external + NEW_RECORD, null, List.of(DEPT_FIRST + suffix));
        exchange(post(PROFILE_IMPORT).header("Authorization", token), new Requests.UserImport(List.of(row)), FORBIDDEN);
        exchange(post(IDENTITY_IMPORT).header("Authorization", token), identity(row.externalId(), NAME, SHORT_PASSWORD, List.of(d1)), FORBIDDEN);
        assertThat(call(get(USERS).param("keyword", row.externalId()), null, OK).path("items")).isEmpty();
    }

    @DisplayName("R2a 身份导入支持首次建账号和确定性更新，拒绝不存在的部门")
    @Test void identityImportReusesUserIdAndRefreshesCredential() throws Exception {
        String username = external + NEW_RECORD;
        JsonNode created = call(post(IDENTITY_IMPORT), identity(username, NAME, SHORT_PASSWORD, List.of(d1)), OK);
        user = created.path("items").path(0).path("userId").asLong();
        assertThat(user).isPositive();
        long login = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(login));
        call(put(grant(role)), Map.of(), OK);
        identityLogin(username, SHORT_PASSWORD, OK);

        JsonNode updated = call(post(IDENTITY_IMPORT), identity(username, UPDATED, NEW_PASSWORD, List.of()), OK);
        assertThat(updated.required("total").asInt()).isEqualTo(1);
        assertThat(updated.path("items").path(0).path("status").asText()).isEqualTo("imported");
        assertThat(updated.path("items").path(0).path("userId").asLong()).isEqualTo(user);
        identityLogin(username, SHORT_PASSWORD, UNAUTHORIZED);
        identityLogin(username, NEW_PASSWORD, OK);
        assertThat(findUser(username).path("name").asText()).isEqualTo(UPDATED);
        assertThat(findUser(username).path("departmentIds")).isEmpty();
        assertGrants(role);

        call(post(IDENTITY_IMPORT), identity(username, BAD_NAME, SHORT_PASSWORD, List.of(UNKNOWN)), MISSING);
        assertThat(findUser(username).path("name").asText()).isEqualTo(UPDATED);
        identityLogin(username, NEW_PASSWORD, OK);
    }

    private Requests.IdentityUserImport identity(String username, String name, String password, List<Long> departments) {
        return new Requests.IdentityUserImport(List.of(new Requests.IdentityUserRow(name, username, password, EMAIL, departments)));
    }

    private void identityLogin(String username, String password, int expected) throws Exception {
        exchange(post(LOGIN_PATH), new Requests.IdentityLogin(username, password, List.of(APP_CODE + suffix)), expected);
    }



    private JsonNode findUser(String username) throws Exception {
        JsonNode page = call(get(USERS).param("keyword", username), null, OK);
        assertThat(page.path("total").asInt()).isEqualTo(1);
        return page.path("items").path(0);
    }

    private List<Long> departments(JsonNode profile) {
        JsonNode ids = profile.required("departmentIds");
        return IntStream.range(0, ids.size()).mapToObj(i -> ids.get(i).longValue()).toList();
    }

    private void assertResult(JsonNode result, int created, int updated, String invalid) {
        assertThat(result.path("created").asInt()).isEqualTo(created);
        assertThat(result.path("updated").asInt()).isEqualTo(updated);
        assertThat(result.path("failed")).hasSize(1);
        assertThat(result.path("failed").path(0).path("line").asInt()).isEqualTo(3);
        assertThat(result.path("failed").path(0).path("externalId").asText()).isEqualTo(invalid);
        assertThat(result.path("failed").path(0).path("error").asText()).contains(UNKNOWN_DEPT);
    }
}
