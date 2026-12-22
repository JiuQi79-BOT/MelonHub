package com.melonhub.rbac.requirements.a_org_app;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

abstract class R02_UserLifecycleHttpFixture extends RequirementHttpSupport {
    protected static final String IDENTITY_LOGIN = "/auth/login", CURRENT_USER = "/auth/me";
    protected static final String CREDENTIAL = "/identity-password", SESSIONS = "/sessions", STATUS = "/status";
    protected static final String APP_ONE = "s1-", APP_TWO = "s2-", DEPT = "transfer-", ACCOUNT = "org-operator-";
    protected static final String TEAM = "调入部门", FULL_NAME = "实验员", PROFILE_UPDATE = "修改姓名", MAIL = "lab@example.test";
    protected static final String SECOND_PERSON = "-second", RENAMED = "-renamed";
    protected static final String SHORTEST_PASSWORD = "M3lonK!t", UTF8_LIMIT = "密".repeat(24), OVER_UTF8_LIMIT = UTF8_LIMIT + "x";
    protected static final String NOT_A_WILDCARD = "%";
    protected static final String APP_HEADER = "X-MelonHub-Application";
    protected static final Requests.Enabled ENABLED = new Requests.Enabled(true), DISABLED = new Requests.Enabled(false);
    protected static final List<Integer> PAGE_SIZES = List.of(0, 1, 201);
    protected static final Map<Integer, Integer> NORMALIZED_SIZES = Map.of(0, 1, 1, 1, 201, 200);
    protected static final int BELOW_FIRST_PAGE = 0, FIRST_PAGE = 1, SECOND_PAGE = 2, END_PAGE = 3;

    protected long secondDepartment() throws Exception { return create(DEPTS, new Requests.Department(TEAM, DEPT + suffix), OK); }

    protected String scopedOperator() throws Exception {
        String username = ACCOUNT + suffix;
        auth.createAccount(new Requests.Account(username, null, AdminPrincipal.ADMIN, PASSWORD, true, null,
                true, null, null, AdminPrincipal.MANAGER, false, List.of(d1)), ROOT);
        return login(username);
    }

    protected String userPath() { return USERS + "/" + user; }

    protected JsonNode profile(String username) throws Exception {
        for (JsonNode row : call(get(USERS).param("keyword", username), null, OK).path("items")) {
            if (username.equals(row.path("externalId").asText())) return row;
        }
        throw new AssertionError(username);
    }

    protected List<Long> ids(JsonNode array) {
        return IntStream.range(0, array.size()).mapToObj(i -> array.get(i).longValue()).toList();
    }

    protected JsonNode callIdentityLogin(String name, String password, int expected) throws Exception {
        return exchange(post(IDENTITY_LOGIN), new Requests.IdentityLogin(name, password, List.of(APP_ONE + suffix, APP_TWO + suffix)), expected);
    }

    protected String identityLogin(String name, String password) throws Exception {
        return "Bearer " + callIdentityLogin(name, password, OK).required("accessToken").asText();
    }

    protected void assertIdentity(String token, int expected) throws Exception {
        for (String code : List.of(APP_ONE + suffix, APP_TWO + suffix)) {
            exchange(get(CURRENT_USER).header("Authorization", token).header(APP_HEADER, code), null, expected);
        }
    }
}
