package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CardinalityLowerAndUpperBoundsCoverBothRelationshipsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void cardinalityLowerAndUpperBoundsCoverBothRelationships() throws Exception {
        long first = role(Set.of(loginOne), Set.of());
        long other = role(Set.of(loginTwo), Set.of());
        constraint(USER_ROLE_SCOPE,CARDINALITY,EXACTLY_ONE);
        send(put(grantPath(first)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(other)), Map.of()).andExpect(status().isConflict());
        send(delete(grantPath(first)), null).andExpect(status().isConflict());
        constraint(ROLE_PERMISSION_SCOPE,CARDINALITY,EXACTLY_ONE);
        role(Set.of(pageOne), Set.of());
        send(post(ROLES), new RoleInput(ABOVE_LIMIT_ROLE_PREFIX + suffix, ABOVE_LIMIT_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of(loginOne, loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CARDINALITY_CONFLICT));
        send(post(ROLES), new RoleInput(BELOW_LIMIT_ROLE_PREFIX + suffix, BELOW_LIMIT_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CARDINALITY_CONFLICT));
    }
}
