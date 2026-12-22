package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportRow;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.Totp;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class UnifiedConsoleSecurityHttpTest extends RequirementHttpSupport {
    private static final String CONSOLE = "/api/auth/console";
    private static final String SIGN_IN = CONSOLE + "/login", PROFILE = CONSOLE + "/me";
    private static final String SIGN_OUT = CONSOLE + "/logout", CHANGE_PASSWORD = CONSOLE + "/password";
    private static final String SETUP = CONSOLE + "/mfa/setup", CONFIRM = CONSOLE + "/mfa/confirm";
    private static final String DISABLE = CONSOLE + "/mfa/disable";
    private static final String CONSOLE_LOGIN = "console.login", ORG_VIEW = "org.view", ROLE_MANAGE = "role.manage";
    private static final String IMPORT_FUNCTION = "authorization.import", ASSIGN_FUNCTION = "authorization.assign";
    private static final String IMPORTED_ROLE = "imported-role-", IMPORT_TARGET = "import-subject-";
    private static final String CONSOLE_SUFFIX = "-console", EXISTING_PREFIX = "existing-", MISSING_PREFIX = "missing-";
    private static final String SECOND_DEPARTMENT = "另一个部门", EXCLUDED_DEPARTMENT = "范围外部门";
    private static final String SECOND_CODE = "scope-second-", EXCLUDED_CODE = "scope-hidden-";
    private static final String NO_CODE = "000000", CODE_REQUIRED = "MFA_REQUIRED", CODE_INVALID = "MFA_INVALID";
    private static final String WRONG_PASSWORD = "Wrong-Only-Passw0rd";
    private static final String MAX_PASSWORD = "密".repeat(24), OVER_MAX_PASSWORD = MAX_PASSWORD + "a";
    private static final String DEPARTMENT = "DEPARTMENT", APPLICATION = "APPLICATION", PLATFORM = "PLATFORM";
    private static final Map<String, String> FIXED_CREDENTIAL_FAILURES = Map.of(
            MISSING_PREFIX, PASSWORD, EXISTING_PREFIX, WRONG_PASSWORD);
    private static final List<Map<String, Object>> INVALID_SCOPES = List.of(
            Map.of("kind", DEPARTMENT), Map.of("kind", APPLICATION),
            Map.of("kind", PLATFORM, "targetId", 1), Map.of("kind", DEPARTMENT, "departmentIds", List.of()),
            Map.of("kind", APPLICATION, "departmentIds", List.of(1)));
    private static final int SINGLE_DEPARTMENT = 1, TWO_DEPARTMENTS = 2;
    private static final int PRIOR_STEP = 1, EXPIRED_STEP = 2;

    @Autowired private IdentityUseCase identity;

    @Test
    void unifiedLoginRejectsUnknownWrongAndDisabledCredentials() throws Exception {
        provision(EXISTING_PREFIX + suffix, Set.of(CONSOLE_LOGIN));
        for (var attempt : FIXED_CREDENTIAL_FAILURES.entrySet()) {
            assertThat(signIn(attempt.getKey() + suffix, attempt.getValue(), null, UNAUTHORIZED).path("code").asText())
                    .isEqualTo("UNAUTHORIZED");
        }
        String token = bearer(signIn(EXISTING_PREFIX + suffix, PASSWORD, null, OK));
        call(patch(USERS + "/" + user + "/status"), new Requests.Enabled(false), OK);
        exchange(get(PROFILE).header("Authorization", token), null, UNAUTHORIZED);
        signIn(EXISTING_PREFIX + suffix, PASSWORD, null, UNAUTHORIZED);
    }

    @Test
    void unifiedPasswordRejectsWrongCurrentAndSeventyThreeBytesBeforeAcceptingSeventyTwo() throws Exception {
        provision(external + CONSOLE_SUFFIX, Set.of(CONSOLE_LOGIN));
        String username = external + CONSOLE_SUFFIX;
        String token = bearer(signIn(username, PASSWORD, null, OK));
        var request = put(CHANGE_PASSWORD).header("Authorization", token);

        exchange(request, new Requests.PasswordChange(WRONG_PASSWORD, MAX_PASSWORD), UNAUTHORIZED);
        exchange(request, new Requests.PasswordChange(PASSWORD, OVER_MAX_PASSWORD), BAD);
        exchange(get(PROFILE).header("Authorization", token), null, OK);
        exchange(request, new Requests.PasswordChange(PASSWORD, MAX_PASSWORD), EMPTY);
        exchange(get(PROFILE).header("Authorization", token), null, UNAUTHORIZED);
        signIn(username, PASSWORD, null, UNAUTHORIZED);

        String fresh = bearer(signIn(username, MAX_PASSWORD, null, OK));
        exchange(post(SIGN_OUT).header("Authorization", fresh), null, EMPTY);
        exchange(post(SIGN_OUT).header("Authorization", fresh), null, UNAUTHORIZED);
    }

    @Test
    void unifiedMfaRejectsInvalidTransitionsAndAcceptsAdjacentTimeStep() throws Exception {
        String username = external + CONSOLE_SUFFIX;
        provision(username, Set.of(CONSOLE_LOGIN));
        String token = bearer(signIn(username, PASSWORD, null, OK));

        exchange(post(SETUP), null, UNAUTHORIZED);
        exchange(post(CONFIRM).header("Authorization", token), Map.of("code", NO_CODE), BAD);
        exchange(post(DISABLE).header("Authorization", token), new Requests.MfaDisable(PASSWORD, NO_CODE), BAD);
        JsonNode pending = exchange(post(SETUP).header("Authorization", token), null, OK);
        String secret = pending.required("secret").asText();
        assertThat(pending.required("uri").asText()).startsWith("otpauth://totp/");
        long step = Totp.currentStep();
        String expired = Totp.codeAt(secret, step - EXPIRED_STEP);
        while (Totp.verify(secret, expired) != null) {
            expired = Totp.codeAt(secret, --step - EXPIRED_STEP);
        }
        JsonNode denied = exchange(post(CONFIRM).header("Authorization", token), Map.of("code", expired), BAD);
        assertThat(denied.required("code").asText()).isEqualTo(CODE_INVALID);
        String current = Totp.codeAt(secret, Totp.currentStep());
        exchange(post(CONFIRM).header("Authorization", token), Map.of("code", current), OK);
        exchange(get(PROFILE).header("Authorization", token), null, UNAUTHORIZED);
        assertThat(signIn(username, PASSWORD, null, UNAUTHORIZED).required("code").asText()).isEqualTo(CODE_REQUIRED);

        // Leave an unused time step under the same secret to exercise clock drift without sleeping.
        long accepted = Totp.currentStep() + PRIOR_STEP;
        db.update("UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?", accepted - PRIOR_STEP, user);
        String adjacent = Totp.codeAt(secret, accepted);
        String secondToken = bearer(signIn(username, PASSWORD, adjacent, OK));
        exchange(post(SETUP).header("Authorization", secondToken), null, CONFLICT);
        var disable = post(DISABLE).header("Authorization", secondToken);
        JsonNode wrongPassword = exchange(disable, new Requests.MfaDisable(WRONG_PASSWORD, adjacent), BAD);
        assertThat(wrongPassword.required("code").asText()).isEqualTo("BAD_CREDENTIALS");
        JsonNode replay = exchange(disable, new Requests.MfaDisable(PASSWORD, adjacent), BAD);
        assertThat(replay.required("code").asText()).isEqualTo(CODE_INVALID);
        assertThat(exchange(get(PROFILE).header("Authorization", secondToken), null, OK).required("mfaEnabled").asBoolean())
                .isTrue();
    }

    @Test
    void currentConsoleScopeControlsTheNextRequestAndCannotDelegateBeyondIt() throws Exception {
        String username = external + CONSOLE_SUFFIX;
        provision(username, Set.of(CONSOLE_LOGIN, ORG_VIEW, ROLE_MANAGE));
        long otherDepartment = r.department(new Requests.Department(SECOND_DEPARTMENT, SECOND_CODE + suffix), null, ACTOR);
        r.department(new Requests.Department(EXCLUDED_DEPARTMENT, EXCLUDED_CODE + suffix), null, ACTOR);
        String scope = AUTH + "/console-operators/" + user + "/scope";
        JsonNode initial = view(scope);
        assertThat(initial.isMissingNode() || initial.isNull()).isTrue();

        String token = bearer(signIn(username, PASSWORD, null, OK));
        exchange(get(DEPTS).header("Authorization", token), null, FORBIDDEN);
        call(put(scope), Map.of("kind", DEPARTMENT, "departmentIds", List.of(d1)), EMPTY);
        assertThat(view(scope).required("targetId").asLong()).isEqualTo(d1);
        assertThat(departments(token).size()).isEqualTo(SINGLE_DEPARTMENT);
        assertThat(departments(token).get(0).required("id").asLong()).isEqualTo(d1);

        call(put(scope), Map.of("kind", DEPARTMENT, "targetId", otherDepartment), EMPTY);
        assertThat(view(scope).required("targetId").asLong()).isEqualTo(otherDepartment);
        assertThat(departments(token).size()).isEqualTo(SINGLE_DEPARTMENT);
        assertThat(departments(token).get(0).required("id").asLong()).isEqualTo(otherDepartment);
        for (var input : INVALID_SCOPES) call(put(scope), input, BAD);
        call(put(scope), Map.of("kind", DEPARTMENT, "targetId", UNKNOWN), MISSING);

        String targetScope = AUTH + "/console-operators/" + UNKNOWN + "/scope";
        exchange(get(targetScope).header("Authorization", token), null, FORBIDDEN);
        exchange(put(targetScope).header("Authorization", token), Map.of("kind", PLATFORM), FORBIDDEN);
        assertThat(departments(token).size()).isEqualTo(SINGLE_DEPARTMENT);
    }

    @Test
    void multipleDepartmentScopesRoundTripRestrictVisibilityAndProtectEachDepartment() throws Exception {
        String username = external + CONSOLE_SUFFIX;
        provision(username, Set.of(CONSOLE_LOGIN, ORG_VIEW));
        long second = r.department(new Requests.Department(SECOND_DEPARTMENT, SECOND_CODE + suffix), null, ACTOR);
        long outside = r.department(new Requests.Department(EXCLUDED_DEPARTMENT, EXCLUDED_CODE + suffix), null, ACTOR);
        String scope = AUTH + "/console-operators/" + user + "/scope";
        String token = bearer(signIn(username, PASSWORD, null, OK));

        call(put(scope), Map.of("kind", DEPARTMENT, "departmentIds", List.of(second, d1)), EMPTY);
        JsonNode saved = view(scope);
        assertThat(saved.required("kind").asText()).isEqualTo(DEPARTMENT);
        assertThat(saved.path("targetId").isIntegralNumber()).isFalse();
        assertThat(saved.required("departmentIds")).extracting(JsonNode::asLong).containsExactlyInAnyOrder(d1, second);
        JsonNode visible = departments(token);
        assertThat(visible.size()).isEqualTo(TWO_DEPARTMENTS);
        assertThat(visible).extracting(row -> row.required("id").asLong()).containsExactlyInAnyOrder(d1, second);
        call(delete(DEPTS + "/" + outside), null, OK);
        call(delete(DEPTS + "/" + d1), null, CONFLICT);
        call(delete(DEPTS + "/" + second), null, CONFLICT);

        call(put(scope), Map.of("kind", DEPARTMENT, "departmentIds", List.of(second)), EMPTY);
        assertThat(view(scope).required("targetId").asLong()).isEqualTo(second);
        assertThat(departments(token)).extracting(row -> row.required("id").asLong()).containsExactly(second);
        call(delete(DEPTS + "/" + d1), null, OK);
        call(delete(DEPTS + "/" + second), null, CONFLICT);
    }

    @Test
    void roleImportRequiresBothFunctionsOnTheCurrentUnifiedConsoleSession() throws Exception {
        String username = external + CONSOLE_SUFFIX;
        provision(username, Set.of(CONSOLE_LOGIN));
        String targetExternal = IMPORT_TARGET + suffix;
        long target = r.user(new Requests.User(PERSON, targetExternal, "", List.of()), null, ACTOR);
        String roleCode = IMPORTED_ROLE + suffix;
        long imported = role(roleCode, NONE, NONE);
        var payload = new GrantImportInput(List.of(new GrantImportRow(targetExternal, roleCode, null)));
        call(put(AUTH + "/console-operators/" + user + "/scope"), Map.of("kind", PLATFORM), EMPTY);
        String token = bearer(signIn(username, PASSWORD, null, OK));
        var request = post(IMPORT).header("Authorization", token);

        exchange(request, payload, FORBIDDEN);
        long assign = role(ASSIGN_FUNCTION + "-" + suffix, NONE, Set.of(consoleFunction(ASSIGN_FUNCTION)));
        long importRole = role(IMPORT_FUNCTION + "-" + suffix, NONE, Set.of(consoleFunction(IMPORT_FUNCTION)));
        call(put(grant(assign)), Map.of(), OK);
        exchange(request, payload, FORBIDDEN);
        call(put(grant(importRole)), Map.of(), OK);
        call(delete(grant(assign)), null, EMPTY);
        exchange(request, payload, FORBIDDEN);
        assertThat(view(AUTH + "/users/" + target + "/roles").size()).isZero();

        call(put(grant(assign)), Map.of(), OK);
        exchange(request, payload, OK);
        assertThat(view(AUTH + "/users/" + target + "/roles").get(0).required("roleId").asLong()).isEqualTo(imported);
        call(delete(grant(importRole)), null, EMPTY);
        exchange(request, payload, FORBIDDEN);
    }

    private JsonNode departments(String token) throws Exception {
        return exchange(get(DEPTS).header("Authorization", token), null, OK);
    }

    private void provision(String username, Set<String> permissionCodes) throws Exception {
        user = identity.provisionUser(new Requests.User(PERSON, username, "", List.of()), PASSWORD, ACTOR);
        var ids = new java.util.HashSet<Long>();
        for (String code : permissionCodes) {
            ids.add(consoleFunction(code));
        }
        long roleId = role("console-" + suffix, NONE, ids);
        call(put(grant(roleId)), Map.of(), OK);
    }

    private long consoleFunction(String code) {
        return db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code=?
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE, code);
    }

    private JsonNode signIn(String username, String password, String code, int expected) throws Exception {
        var body = new HashMap<>(Map.of("username", username, "password", password));
        if (code != null) body.put("mfaCode", code);
        return exchange(post(SIGN_IN), body, expected);
    }

    private String bearer(JsonNode response) {
        return "Bearer " + response.required("accessToken").asText();
    }
}
