package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PerApplicationLimitAndInvalidBoundsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void perApplicationLimitAndInvalidBounds() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        constraint(USER_ROLE_SCOPE, CARDINALITY, Map.of("applicationId", a1, "maximum", APPLICATION_BLOCKED_MAXIMUM));
        send(put(grantPath(b)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CARDINALITY_CONFLICT));
        send(post(CONSTRAINTS), Map.of("scope", USER_ROLE_SCOPE, "type", CARDINALITY,
                "enabled", true, "params", REVERSED_BOUNDS)).andExpect(status().isBadRequest());
    }
}
