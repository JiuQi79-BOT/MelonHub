package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InheritedRolesCannotBypassMutualExclusionOrStatusIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void inheritedRolesCannotBypassMutualExclusionOrStatus() throws Exception {
        long left = role(Set.of(loginOne), Set.of());
        long right = role(Set.of(loginTwo), Set.of());
        long child = role(Set.of(), Set.of(left));
        long third = role(Set.of(), Set.of());
        send(put(grantPath(child)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(third)), Map.of()).andExpect(status().isOk());
        constraint(USER_ROLE_SCOPE, MUTUAL_EXCLUSION, Map.of("leftRoleId", left, "rightRoleId", right));
        send(put(grantPath(right)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(put(ROLES + "/" + third), new RoleInput(INHERITING_ROLE_CODE, INHERITING_ROLE_NAME, EMPTY_TEXT, true, Set.of(right), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        constraint(USER_ROLE_SCOPE, CARDINALITY, Map.of("maximum", INHERITANCE_LIMIT));
        send(get(CONSTRAINT_STATUS).param("userId", Long.toString(user)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].code").value(CARDINALITY_CONFLICT));
    }
}
