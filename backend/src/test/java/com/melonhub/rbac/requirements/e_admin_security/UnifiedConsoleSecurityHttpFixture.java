package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

abstract class UnifiedConsoleSecurityHttpFixture extends RequirementHttpSupport {
    protected static final String CONSOLE = "/api/auth/console";
    protected static final String SIGN_IN = CONSOLE + "/login", PROFILE = CONSOLE + "/me";
    protected static final String SIGN_OUT = CONSOLE + "/logout", CHANGE_PASSWORD = CONSOLE + "/password";
    protected static final String SETUP = CONSOLE + "/mfa/setup", CONFIRM = CONSOLE + "/mfa/confirm";
    protected static final String DISABLE = CONSOLE + "/mfa/disable";
    protected static final String CONSOLE_LOGIN = "console.login", ORG_VIEW = "org.view", ROLE_MANAGE = "role.manage";
    protected static final String IMPORT_FUNCTION = "authorization.import", ASSIGN_FUNCTION = "authorization.assign";
    protected static final String IMPORTED_ROLE = "imported-role-", IMPORT_TARGET = "import-subject-";
    protected static final String CONSOLE_SUFFIX = "-console";
    protected static final String SECOND_DEPARTMENT = "另一个部门", EXCLUDED_DEPARTMENT = "范围外部门";
    protected static final String SECOND_CODE = "scope-second-", EXCLUDED_CODE = "scope-hidden-";
    protected static final String NO_CODE = "000000", CODE_REQUIRED = "MFA_REQUIRED", CODE_INVALID = "MFA_INVALID";
    protected static final String WRONG_PASSWORD = "Wrong-Only-Passw0rd";
    protected static final String MAX_PASSWORD = "密".repeat(24), OVER_MAX_PASSWORD = MAX_PASSWORD + "a";
    protected static final String DEPARTMENT = "DEPARTMENT", APPLICATION = "APPLICATION", PLATFORM = "PLATFORM";
    protected static final List<Map<String, Object>> INVALID_SCOPES = List.of(
            Map.of("kind", DEPARTMENT), Map.of("kind", APPLICATION),
            Map.of("kind", PLATFORM, "targetId", 1), Map.of("kind", DEPARTMENT, "departmentIds", List.of()),
            Map.of("kind", APPLICATION, "departmentIds", List.of(1)));
    protected static final int SINGLE_DEPARTMENT = 1, TWO_DEPARTMENTS = 2;
    protected static final int PRIOR_STEP = 1, EXPIRED_STEP = 2;

    @Autowired protected IdentityUseCase identity;

    protected JsonNode departments(String token) throws Exception {
        return exchange(get(DEPTS).header("Authorization", token), null, OK);
    }

    protected void provision(String username, Set<String> permissionCodes) throws Exception {
        user = identity.provisionUser(new Requests.User(PERSON, username, "", List.of()), PASSWORD, ACTOR);
        var ids = new java.util.HashSet<Long>();
        for (String code : permissionCodes) {
            ids.add(consoleFunction(code));
        }
        long roleId = role("console-" + suffix, NONE, ids);
        call(put(grant(roleId)), Map.of(), OK);
    }

    protected long consoleFunction(String code) {
        return db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code=?
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE, code);
    }

    protected JsonNode signIn(String username, String password, String code, int expected) throws Exception {
        var body = new HashMap<>(Map.of("username", username, "password", password));
        if (code != null) body.put("mfaCode", code);
        return exchange(post(SIGN_IN), body, expected);
    }

    protected String bearer(JsonNode response) {
        return "Bearer " + response.required("accessToken").asText();
    }
}
