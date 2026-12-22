package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class InvalidTreeEditsAreRejectedAndDisablingAnAncestorSuppressesDescendantsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void invalidTreeEditsAreRejectedAndDisablingAnAncestorSuppressesDescendants() throws Exception {
        long submenu = permission(a1, pageOne, "orders:details", PermissionKind.PAGE);
        send(put(permissionPath(a1) + "/" + pageOne), input(submenu, "orders", PermissionKind.PAGE, true))
                .andExpect(status().isConflict());
        send(put(permissionPath(a1) + "/" + pageOne), input(loginTwo, "orders", PermissionKind.PAGE, true))
                .andExpect(status().isBadRequest());
        send(delete(permissionPath(a1) + "/" + pageOne), null).andExpect(status().isConflict());

        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk());
        send(put(permissionPath(a1) + "/" + pageOne), input(loginOne, "orders", PermissionKind.PAGE, false))
                .andExpect(status().isOk());
        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(false))
                .andExpect(jsonPath("$.direct").isEmpty());
    }
}
