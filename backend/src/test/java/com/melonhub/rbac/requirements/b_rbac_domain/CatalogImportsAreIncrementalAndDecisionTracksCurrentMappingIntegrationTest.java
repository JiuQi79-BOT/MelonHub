package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;
import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class CatalogImportsAreIncrementalAndDecisionTracksCurrentMappingIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void catalogImportsAreIncrementalAndDecisionTracksCurrentMapping() throws Exception {
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk());
        OperationInput read = new OperationInput("approve-order", "通过订单", Method.POST, "/orders/{id}/approve", true);
        String catalogPath = AUTHORIZATION + "/applications/" + a1 + "/api-catalog";
        send(get(effectivePath(a1).replace("/permissions", "/api-decision")).param("operation", read.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));

        MockHttpServletResponse response = send(post(catalogPath), read).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        send(put(catalogPath + "/" + operation + "/permissions"), new PermissionMapping(Set.of(loginTwo)))
                .andExpect(status().isBadRequest());
        send(put(catalogPath + "/" + operation + "/permissions"), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        send(get(effectivePath(a1).replace("/permissions", "/api-decision")).param("operation", read.code()), null)
                .andExpect(jsonPath("$.allowed").value(true));

        OperationInput missing = new OperationInput("other", "另一个 API", Method.GET, "/orders", true);
        OperationInput updated = new OperationInput(read.code(), "批准订单", Method.POST, read.route(), false);
        ImportInput batch = new ImportInput(1, List.of(updated, missing));
        send(post(catalogPath + "/preview"), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].change").value("UPDATE")).andExpect(jsonPath("$[1].change").value("CREATE"));
        send(post(catalogPath + "/import"), batch).andExpect(status().isOk());
        send(post(catalogPath + "/preview"), batch).andExpect(jsonPath("$[0].change").value("UNCHANGED"))
                .andExpect(jsonPath("$[1].change").value("UNCHANGED"));
        send(get(catalogPath), null).andExpect(jsonPath("$[0].permissionIds[0]").value(buttonOne))
                .andExpect(jsonPath("$[1].code").value("other"));
        send(get(effectivePath(a1).replace("/permissions", "/api-decision")).param("operation", read.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));
        send(delete(catalogPath + "/" + operation), null).andExpect(status().isConflict());
    }
}
