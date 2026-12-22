package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InheritedPermissionsCannotBypassExclusionAndParentEditsCheckDescendantsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void inheritedPermissionsCannotBypassExclusionAndParentEditsCheckDescendants() throws Exception {
        long issuer = role(Set.of(buttonOne), Set.of());
        long reader = role(Set.of(), Set.of(issuer));
        long reviewer = role(Set.of(loginTwo), Set.of());
        role(Set.of(buttonOne), Set.of(reviewer));
        long rule = constraint(ROLE_PERMISSION_SCOPE, MUTUAL_EXCLUSION,
                Map.of("leftPermissionId", buttonOne, "rightPermissionId", loginTwo));
        send(post(ROLES), new RoleInput(CONFLICTING_CHILD_CODE, CONFLICTING_CHILD_NAME, EMPTY_TEXT, true, Set.of(reader), Set.of(loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(get(CONSTRAINT_STATUS).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(ROLES + "/" + issuer), new RoleInput(EDITED_ISSUER_CODE, EDITED_ISSUER_NAME, EMPTY_TEXT, true,
                Set.of(), Set.of(buttonOne, loginTwo))).andExpect(status().isConflict());
    }
}
