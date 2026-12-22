package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R19_CurrentConsoleScopeControlsNextRequestHttpTest extends UnifiedConsoleSecurityHttpFixture {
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
}
