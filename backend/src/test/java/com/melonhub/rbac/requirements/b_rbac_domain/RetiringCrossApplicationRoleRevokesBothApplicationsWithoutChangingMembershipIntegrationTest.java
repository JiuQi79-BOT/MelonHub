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

class RetiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembershipIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void retiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembership() throws Exception {
        long id = role(Set.of(loginOne, loginTwo), Set.of());
        long rule = constraint(USER_ROLE_SCOPE, CARDINALITY, Map.of("maximum", APPLICATION_BLOCKED_MAXIMUM));
        send(put(grantPath(id)), Map.of()).andExpect(status().isConflict());
        send(put(CONSTRAINTS + "/" + rule), Map.of("scope", USER_ROLE_SCOPE, "type", CARDINALITY,
                "enabled", true, "params", Map.of("maximum", SINGLE_ASSIGNMENT_MAXIMUM))).andExpect(status().isOk());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(true));
        }
        send(delete(grantPath(id)), null).andExpect(status().isNoContent());
        send(delete(ROLES + "/" + id), null).andExpect(status().isNoContent());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        }
        send(get(grantsPath()), null).andExpect(jsonPath("$").isEmpty());
    }
}
