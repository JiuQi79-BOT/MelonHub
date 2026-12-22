package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class PerApplicationLimitAndInvalidBoundsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void perApplicationLimitAndInvalidBounds() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        constraint("USER_ROLE", "CARDINALITY", Map.of("applicationId", a1, "maximum", 0));
        send(put(grantPath(b)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CARDINALITY"));
        send(post(AUTHORIZATION + "/constraints"), Map.of("scope", "USER_ROLE", "type", "CARDINALITY",
                "enabled", true, "params", Map.of("minimum", 2, "maximum", 1))).andExpect(status().isBadRequest());
    }
}
