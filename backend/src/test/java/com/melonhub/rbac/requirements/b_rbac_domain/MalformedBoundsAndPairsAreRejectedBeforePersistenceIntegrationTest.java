package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MalformedBoundsAndPairsAreRejectedBeforePersistenceIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void malformedBoundsAndPairsAreRejectedBeforePersistence() throws Exception {
        for (Map<String, Object> params : MALFORMED_CARDINALITY) {
            send(post(CONSTRAINTS), Map.of("scope",USER_ROLE_SCOPE, "type",CARDINALITY, "params",params, "enabled",true))
                    .andExpect(status().isBadRequest());
        }
        for (PermissionPairRule rule : PERMISSION_PAIR_RULES) {
            for (Map<String, Object> params : rule.invalidPairs(loginOne, loginTwo)) {
                send(post(CONSTRAINTS), Map.of("scope", ROLE_PERMISSION_SCOPE, "type", rule.type(), "params", params, "enabled", true))
                        .andExpect(status().isBadRequest());
            }
            constraint(ROLE_PERMISSION_SCOPE, rule.type(), rule.idsAboveIntRange());
        }
        send(get(CONSTRAINTS), null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }
}
