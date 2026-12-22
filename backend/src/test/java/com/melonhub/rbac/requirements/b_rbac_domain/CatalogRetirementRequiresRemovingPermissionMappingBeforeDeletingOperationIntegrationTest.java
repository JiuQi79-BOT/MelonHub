package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CatalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void catalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperation() throws Exception {
        String catalog = catalogPath(a1);
        long id = responseId(send(post(catalog), READ_ORDER).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        String resource = catalog + "/" + id;
        send(put(resource), UPDATED_READ_ORDER)
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(UPDATED_READ_ORDER.name()));
        long permission = permission(a1, pageOne, READ_ORDER_BUTTON, PermissionKind.BUTTON);
        send(put(resource + PERMISSION_RESOURCES), new PermissionMapping(Set.of(permission))).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isConflict());
        send(put(resource + PERMISSION_RESOURCES), new PermissionMapping(Set.of())).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isNoContent());
        send(delete(permissionPath(a1) + "/" + permission), null).andExpect(status().isNoContent());
        send(get(catalog), null).andExpect(jsonPath("$").isEmpty());
        send(get(permissionPath(a1)), null).andExpect(jsonPath("$[?(@.code == 'orders:read')]").isEmpty());
    }
}
