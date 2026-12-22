package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RegisteredCheckerNeedsNoTableOrEngineChangeIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void registeredCheckerNeedsNoTableOrEngineChange() throws Exception {
        long role = role(Set.of(loginOne), Set.of());
        constraint(USER_ROLE_SCOPE, TIME_WINDOW, Map.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(TIME_WINDOW_CONFLICT));
    }
}
