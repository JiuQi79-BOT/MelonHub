package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class StatusChecksSubjectApplicationAndEnabledBoundariesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void statusChecksSubjectApplicationAndEnabledBoundaries() throws Exception {
        String route = AUTHORIZATION + "/constraints/status";
        send(get(route), null).andExpect(status().isBadRequest());
        send(get(route).param("userId", "1").param("roleId", "1"), null).andExpect(status().isBadRequest());
        long role = role(Set.of(loginOne), Set.of());
        long id = constraint("ROLE_PERMISSION", "CARDINALITY", Map.of("roleId", role, "applicationId", a1, "maximum", 0));
        constraint("ROLE_PERMISSION", "CARDINALITY", Map.of("roleId", 2147483648L, "minimum", 0));
        send(get(route).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules.length()").value(1))
                .andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(get(route).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
        send(get(route).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(put(AUTHORIZATION + "/constraints/" + id + "/enabled"), Map.of("enabled", false)).andExpect(status().isOk());
        send(get(route).param("roleId", Long.toString(role)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
    }
}
