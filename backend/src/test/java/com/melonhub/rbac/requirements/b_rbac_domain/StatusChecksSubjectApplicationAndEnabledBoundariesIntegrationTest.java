package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StatusChecksSubjectApplicationAndEnabledBoundariesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void statusChecksSubjectApplicationAndEnabledBoundaries() throws Exception {
        send(get(CONSTRAINT_STATUS), null).andExpect(status().isBadRequest());
        send(get(CONSTRAINT_STATUS).param("userId", SUBJECT_QUERY_ID).param("roleId", SUBJECT_QUERY_ID), null).andExpect(status().isBadRequest());
        long role = role(Set.of(loginOne), Set.of());
        long id = constraint(ROLE_PERMISSION_SCOPE, CARDINALITY, Map.of("roleId", role, "applicationId", a1, "maximum", APPLICATION_BLOCKED_MAXIMUM));
        constraint(ROLE_PERMISSION_SCOPE, CARDINALITY, Map.of("roleId", FIRST_ID_ABOVE_INT, "minimum", 0));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules.length()").value(1))
                .andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
        send(get(CONSTRAINT_STATUS).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(put(CONSTRAINTS + "/" + id + CONSTRAINT_ENABLED), Map.of("enabled", false)).andExpect(status().isOk());
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(role)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
    }
}
