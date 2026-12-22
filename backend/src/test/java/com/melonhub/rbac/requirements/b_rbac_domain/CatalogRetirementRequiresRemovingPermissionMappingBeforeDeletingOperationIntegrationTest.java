package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class CatalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void catalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperation() throws Exception {
        String catalog = AUTHORIZATION + "/applications/" + a1 + "/api-catalog";
        OperationInput operation = new OperationInput("read-order", "订单", Method.GET, "/orders/{id}", true);
        long id = responseId(send(post(catalog), operation).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        String resource = catalog + "/" + id;
        send(put(resource), new OperationInput(operation.code(), "查看订单", Method.GET, "/orders/{id}", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("查看订单"));
        long permission = permission(a1, pageOne, "orders:read", PermissionKind.BUTTON);
        send(put(resource + "/permissions"), new PermissionMapping(Set.of(permission))).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isConflict());
        send(put(resource + "/permissions"), new PermissionMapping(Set.of())).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isNoContent());
        send(delete(permissionPath(a1) + "/" + permission), null).andExpect(status().isNoContent());
        send(get(catalog), null).andExpect(jsonPath("$").isEmpty());
        send(get(permissionPath(a1)), null).andExpect(jsonPath("$[?(@.code == 'orders:read')]").isEmpty());
    }
}
