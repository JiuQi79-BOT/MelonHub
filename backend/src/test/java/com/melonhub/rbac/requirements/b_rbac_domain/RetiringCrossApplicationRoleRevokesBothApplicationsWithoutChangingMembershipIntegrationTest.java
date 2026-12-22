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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class RetiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembershipIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void retiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembership() throws Exception {
        long id = role(Set.of(loginOne, loginTwo), Set.of());
        long rule = constraint("USER_ROLE", "CARDINALITY", Map.of("maximum", 0));
        send(put(grantPath(id)), Map.of()).andExpect(status().isConflict());
        send(put(AUTHORIZATION + "/constraints/" + rule), Map.of("scope", "USER_ROLE", "type", "CARDINALITY",
                "enabled", true, "params", Map.of("maximum", 1))).andExpect(status().isOk());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(true));
        }
        send(delete(grantPath(id)), null).andExpect(status().isNoContent());
        send(delete(AUTHORIZATION + "/roles/" + id), null).andExpect(status().isNoContent());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        }
        send(get(AUTHORIZATION + "/users/" + user + "/roles"), null).andExpect(jsonPath("$").isEmpty());
    }
}
