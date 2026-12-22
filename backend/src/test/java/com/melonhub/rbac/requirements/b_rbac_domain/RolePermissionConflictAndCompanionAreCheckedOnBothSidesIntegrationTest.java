package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class RolePermissionConflictAndCompanionAreCheckedOnBothSidesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void rolePermissionConflictAndCompanionAreCheckedOnBothSides() throws Exception {
        constraint("ROLE_PERMISSION", "MUTUAL_EXCLUSION", Map.of("leftPermissionId", loginOne, "rightPermissionId", loginTwo));
        constraint("ROLE_PERMISSION", "CO_OCCURRENCE", Map.of("requiredPermissionId", buttonOne, "companionPermissionId", pageOne));
        send(post(AUTHORIZATION + "/roles"), new RoleInput("both", "both", "", true, Set.of(), Set.of(loginOne, loginTwo, buttonOne)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.violations.length()").value(2));
        role(Set.of(buttonOne, pageOne), Set.of());
    }
}
