package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02_UserLifecycleHttpTest extends RequirementHttpSupport {
    private static final String IDENTITY_LOGIN = "/auth/login", CURRENT_USER = "/auth/me";
    private static final String CREDENTIAL = "/identity-password", SESSIONS = "/sessions", STATUS = "/status";
    private static final String APP_ONE = "s1-", APP_TWO = "s2-", DEPT = "transfer-", ACCOUNT = "org-operator-";
    private static final String TEAM = "调入部门", FULL_NAME = "实验员", PROFILE_UPDATE = "修改姓名", MAIL = "lab@example.test";
    private static final String SECOND_PERSON = "-second", RENAMED = "-renamed";
    private static final String SHORTEST_PASSWORD = "M3lonK!t", UTF8_LIMIT = "密".repeat(24), OVER_UTF8_LIMIT = UTF8_LIMIT + "x";
    private static final String NOT_A_WILDCARD = "%";
    private static final String APP_HEADER = "X-MelonHub-Application";
    private static final Requests.Enabled ENABLED = new Requests.Enabled(true), DISABLED = new Requests.Enabled(false);
    private static final List<Integer> PAGE_SIZES = List.of(0, 1, 201);
    private static final Map<Integer, Integer> NORMALIZED_SIZES = Map.of(0, 1, 1, 1, 201, 200);
    private static final int BELOW_FIRST_PAGE = 0, FIRST_PAGE = 1, SECOND_PAGE = 2, END_PAGE = 3;

    @DisplayName("R2 多部门用户分页，页码及页大小归一化，关键词按字面匹配")
    @Test void usersArePagedAndSearchable() throws Exception {
        long other = secondDepartment();
        long person = create(USERS, new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL,
                List.of(d1, other, other), null), OK);
        for (int requested : PAGE_SIZES) {
            JsonNode result = call(get(USERS).param("keyword", external)
                    .param("page", String.valueOf(BELOW_FIRST_PAGE)).param("size", String.valueOf(requested)), null, OK);
            assertThat(result.path("total").asInt()).isEqualTo(2);
            assertThat(result.path("page").asInt()).isEqualTo(FIRST_PAGE);
            assertThat(result.path("size").asInt()).isEqualTo(NORMALIZED_SIZES.get(requested));
        }
        JsonNode match = call(get(USERS).param("keyword", external).param("departmentId", String.valueOf(other)), null, OK);
        assertThat(match.path("total").asInt()).isEqualTo(1);
        assertThat(match.path("items").path(0).path("id").asLong()).isEqualTo(person);
        assertThat(ids(match.path("items").path(0).path("departmentIds"))).containsExactlyInAnyOrder(d1, other);
        assertThat(call(get(USERS).param("keyword", NOT_A_WILDCARD), null, OK).path("items")).isEmpty();
        assertThat(call(get(USERS).param("keyword", external).param("page", String.valueOf(SECOND_PAGE))
                .param("size", "1"), null, OK).path("items")).hasSize(1);
        assertThat(call(get(USERS).param("keyword", external).param("page", String.valueOf(END_PAGE))
                .param("size", "1"), null, OK).path("items")).isEmpty();

        call(patch(USERS + "/" + person + STATUS), DISABLED, OK);
        assertThat(call(get(USERS).param("keyword", external).param("enabled", "false"), null, OK).path("total").asInt()).isEqualTo(1);
        assertThat(call(get(USERS).param("keyword", external).param("enabled", "true"), null, OK).path("total").asInt()).isEqualTo(1);
    }

    @DisplayName("R2 多应用会话和既有授予跨调岗保留，改外部标识、停用及强制下线立即撤销会话")
    @Test void membershipsKeepSessionsWhileIdentityAndAccountChangesRevokeThem() throws Exception {
        long other = secondDepartment();
        user = create(USERS, new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL,
                List.of(d1), SHORTEST_PASSWORD), OK);
        String username = external + SECOND_PERSON;
        String path = userPath();
        long firstLogin = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long secondLogin = permission(a2, null, LOGIN, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(firstLogin, secondLogin));
        call(put(grant(role)), Map.of(), OK);

        String first = identityLogin(username, SHORTEST_PASSWORD);
        for (List<Long> departments : List.of(List.of(other), List.of(d1, other), List.<Long>of())) {
            call(put(path), new Requests.User(FULL_NAME, username, MAIL, departments), OK);
            assertThat(ids(profile(username).path("departmentIds"))).containsExactlyInAnyOrderElementsOf(departments);
            assertIdentity(first, OK);
            assertGrants(role);
        }

        call(put(path), new Requests.User(PROFILE_UPDATE, username, MAIL, List.of()), OK);
        assertIdentity(first, OK);
        String renamed = username + RENAMED;
        call(put(path), new Requests.User(PROFILE_UPDATE, renamed, MAIL, List.of()), OK);
        assertIdentity(first, UNAUTHORIZED);
        callIdentityLogin(username, SHORTEST_PASSWORD, UNAUTHORIZED);
        String second = identityLogin(renamed, SHORTEST_PASSWORD);

        call(put(path + CREDENTIAL), new Requests.IdentityPassword(OVER_UTF8_LIMIT), BAD);
        assertIdentity(second, OK);
        call(put(path + CREDENTIAL), new Requests.IdentityPassword(UTF8_LIMIT), OK);
        assertIdentity(second, UNAUTHORIZED);
        callIdentityLogin(renamed, SHORTEST_PASSWORD, UNAUTHORIZED);

        String third = identityLogin(renamed, UTF8_LIMIT);
        call(patch(path + STATUS), DISABLED, OK);
        assertIdentity(third, UNAUTHORIZED);
        callIdentityLogin(renamed, UTF8_LIMIT, UNAUTHORIZED);
        assertGrants(role);
        call(patch(path + STATUS), ENABLED, OK);

        String fourth = identityLogin(renamed, UTF8_LIMIT);
        String fifth = identityLogin(renamed, UTF8_LIMIT);
        assertThat(call(delete(path + SESSIONS), null, OK).required("revoked").intValue()).isEqualTo(2);
        assertIdentity(fourth, UNAUTHORIZED);
        assertIdentity(fifth, UNAUTHORIZED);
        assertThat(call(delete(path + SESSIONS), null, OK).required("revoked").intValue()).isZero();
        assertGrants(role);

        String last = identityLogin(renamed, UTF8_LIMIT);
        call(delete(path), null, OK);
        assertIdentity(last, UNAUTHORIZED);
        assertThat(call(get(USERS).param("keyword", renamed), null, OK).path("items")).isEmpty();
        call(delete(path), null, MISSING);
    }

    @DisplayName("R2 未覆盖全部部门时仅可调整本部门成员关系")
    @Test void scopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnership() throws Exception {
        long other = secondDepartment();
        String scoped = scopedOperator();
        for (List<Long> rejected : List.of(List.<Long>of(), List.of(other), List.of(d1, other))) {
            exchange(post(USERS).header("Authorization", scoped),
                    new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL, rejected, null), FORBIDDEN);
        }
        String ownedExternal = external + SECOND_PERSON;
        long owned = exchange(post(USERS).header("Authorization", scoped),
                new Requests.UserCreate(FULL_NAME, ownedExternal, MAIL, List.of(d1), SHORTEST_PASSWORD), OK).path("id").asLong();
        assertThat(owned).isPositive();
        String ownedPath = USERS + "/" + owned;
        exchange(put(ownedPath + CREDENTIAL).header("Authorization", scoped), new Requests.IdentityPassword(UTF8_LIMIT), OK);
        exchange(delete(ownedPath + SESSIONS).header("Authorization", scoped), null, OK);
        exchange(patch(ownedPath + STATUS).header("Authorization", scoped), DISABLED, OK);
        assertThat(profile(ownedExternal).path("enabled").asBoolean()).isFalse();
        exchange(patch(ownedPath + STATUS).header("Authorization", scoped), ENABLED, OK);

        String path = userPath();
        call(put(path), new Requests.User(FULL_NAME, external, MAIL, List.of(d1, other)), OK);
        var valid = new Requests.User(FULL_NAME, external, MAIL, List.of(d1, other));
        for (Requests.User forbidden : List.of(
                new Requests.User(FULL_NAME, external, MAIL, List.of(d1)),
                new Requests.User(PROFILE_UPDATE, external, MAIL, valid.departmentIds()),
                new Requests.User(FULL_NAME, external + RENAMED, MAIL, valid.departmentIds()),
                new Requests.User(FULL_NAME, external, "", valid.departmentIds()))) {
            exchange(put(path).header("Authorization", scoped), forbidden, FORBIDDEN);
        }
        exchange(patch(path + STATUS).header("Authorization", scoped), DISABLED, FORBIDDEN);
        exchange(put(path + CREDENTIAL).header("Authorization", scoped), new Requests.IdentityPassword(UTF8_LIMIT), FORBIDDEN);
        exchange(delete(path + SESSIONS).header("Authorization", scoped), null, FORBIDDEN);
        exchange(delete(path).header("Authorization", scoped), null, FORBIDDEN);
        exchange(get(USERS).param("departmentId", String.valueOf(other)).header("Authorization", scoped), null, FORBIDDEN);

        var localRemoval = new Requests.User(FULL_NAME, external, MAIL, List.of(other));
        exchange(put(path).header("Authorization", scoped), localRemoval, OK);
        assertThat(ids(profile(external).path("departmentIds"))).containsExactly(other);
        exchange(put(path).header("Authorization", scoped), valid, FORBIDDEN);
        exchange(delete(ownedPath).header("Authorization", scoped), null, OK);

        call(put(path), new Requests.User(FULL_NAME, external, MAIL, List.of()), OK);
        exchange(delete(path + SESSIONS).header("Authorization", scoped), null, FORBIDDEN);
    }

    @DisplayName("R2 缺失部门或用户目标拒绝写入，重复外部标识保持唯一")
    @Test void missingMembershipTargetsAndDuplicateExternalIdsAreRejected() throws Exception {
        var invalid = new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL, List.of(UNKNOWN), null);
        call(post(USERS), invalid, MISSING);
        call(put(userPath()), invalid.profile(), MISSING);
        assertThat(profile(external).path("departmentIds")).isEmpty();
        call(put(USERS + "/" + UNKNOWN), new Requests.User(FULL_NAME, external, MAIL, List.of(d1)), MISSING);
        call(put(USERS + "/" + UNKNOWN + CREDENTIAL), new Requests.IdentityPassword(SHORTEST_PASSWORD), MISSING);
        call(patch(USERS + "/" + UNKNOWN + STATUS), DISABLED, MISSING);
        call(delete(USERS + "/" + UNKNOWN + SESSIONS), null, MISSING);
        call(delete(USERS + "/" + UNKNOWN), null, MISSING);
        call(post(USERS), new Requests.UserCreate(FULL_NAME, external, MAIL, List.of(), null), CONFLICT);
    }

    private long secondDepartment() throws Exception { return create(DEPTS, new Requests.Department(TEAM, DEPT + suffix), OK); }

    private String scopedOperator() throws Exception {
        String username = ACCOUNT + suffix;
        auth.createAccount(new Requests.Account(username, null, AdminPrincipal.ADMIN, PASSWORD, true, null,
                true, null, null, AdminPrincipal.MANAGER, false, List.of(d1)), ROOT);
        return login(username);
    }

    private String userPath() { return USERS + "/" + user; }

    private JsonNode profile(String username) throws Exception {
        for (JsonNode row : call(get(USERS).param("keyword", username), null, OK).path("items")) {
            if (username.equals(row.path("externalId").asText())) return row;
        }
        throw new AssertionError(username);
    }

    private List<Long> ids(JsonNode array) {
        return IntStream.range(0, array.size()).mapToObj(i -> array.get(i).longValue()).toList();
    }

    private JsonNode callIdentityLogin(String name, String password, int expected) throws Exception {
        return exchange(post(IDENTITY_LOGIN), new Requests.IdentityLogin(name, password, List.of(APP_ONE + suffix, APP_TWO + suffix)), expected);
    }

    private String identityLogin(String name, String password) throws Exception {
        return "Bearer " + callIdentityLogin(name, password, OK).required("accessToken").asText();
    }

    private void assertIdentity(String token, int expected) throws Exception {
        for (String code : List.of(APP_ONE + suffix, APP_TWO + suffix)) {
            exchange(get(CURRENT_USER).header("Authorization", token).header(APP_HEADER, code), null, expected);
        }
    }
}
