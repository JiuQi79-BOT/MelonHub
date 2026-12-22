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

class EditingAncestorChecksEveryExistingChildBeforeWritingIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void editingAncestorChecksEveryExistingChildBeforeWriting() throws Exception {
        long parent = role(Set.of(pageOne), Set.of());
        long middle = role(Set.of(), Set.of(parent));
        long child = role(Set.of(buttonOne), Set.of(middle));
        constraint(ROLE_PERMISSION_SCOPE, MUTUAL_EXCLUSION,
                Map.of("leftPermissionId", buttonOne, "rightPermissionId", loginTwo));
        send(put(ROLES + "/" + parent), new RoleInput(PARENT_ROLE_CODE, ANCESTOR_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of(loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(child)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
    }
}
