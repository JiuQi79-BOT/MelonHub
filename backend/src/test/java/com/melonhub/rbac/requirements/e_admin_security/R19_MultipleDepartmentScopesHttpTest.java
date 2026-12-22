package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R19_MultipleDepartmentScopesHttpTest extends UnifiedConsoleSecurityHttpFixture {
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
}
