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

class InheritedCompanionCountsOnceAcrossDiamondWithoutAutomaticMenuAncestorsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void inheritedCompanionCountsOnceAcrossDiamondWithoutAutomaticMenuAncestors() throws Exception {
        long parent = role(Set.of(pageOne), Set.of());
        long left = role(Set.of(), Set.of(parent));
        long right = role(Set.of(), Set.of(parent));
        constraint(ROLE_PERMISSION_SCOPE, CO_OCCURRENCE, Map.of("requiredPermissionId", buttonOne, "companionPermissionId", pageOne));
        constraint(ROLE_PERMISSION_SCOPE, CARDINALITY, Map.of("applicationId", a1, "maximum", INHERITANCE_LIMIT));
        long child = role(Set.of(buttonOne), Set.of(left, right));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(child)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
        send(put(ROLES + "/" + parent), new RoleInput(PARENT_ROLE_CODE, DIAMOND_PARENT_NAME, EMPTY_TEXT, true, Set.of(), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CO_OCCURRENCE_CONFLICT));
    }
}
