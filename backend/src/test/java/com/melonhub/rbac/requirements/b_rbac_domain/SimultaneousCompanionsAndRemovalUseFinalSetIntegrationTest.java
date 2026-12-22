package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SimultaneousCompanionsAndRemovalUseFinalSetIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void simultaneousCompanionsAndRemovalUseFinalSet() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        long rule = constraint(USER_ROLE_SCOPE, CO_OCCURRENCE, Map.of("requiredRoleId", a, "companionRoleId", b));
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CO_OCCURRENCE_CONFLICT))
                .andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(grantsPath()), Map.of("roleIds", List.of(a, b)))
                .andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isConflict());
        send(get(CONSTRAINT_STATUS).param("userId", Long.toString(user)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
        send(put(CONSTRAINTS + "/" + rule + CONSTRAINT_ENABLED), Map.of("enabled", false)).andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isNoContent());
        send(delete(CONSTRAINTS + "/" + rule), null).andExpect(status().isOk());
    }
}
