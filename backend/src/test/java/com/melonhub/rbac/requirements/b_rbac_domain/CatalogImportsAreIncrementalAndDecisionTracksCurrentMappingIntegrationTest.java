package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CatalogImportsAreIncrementalAndDecisionTracksCurrentMappingIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void catalogImportsAreIncrementalAndDecisionTracksCurrentMapping() throws Exception {
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk());
        String catalogPath = catalogPath(a1);
        send(get(userApplicationPath(a1) + API_DECISION).param("operation", APPROVE_ORDER.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));

        MockHttpServletResponse response = send(post(catalogPath), APPROVE_ORDER).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        send(put(catalogPath + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of(loginTwo)))
                .andExpect(status().isBadRequest());
        send(put(catalogPath + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        send(get(userApplicationPath(a1) + API_DECISION).param("operation", APPROVE_ORDER.code()), null)
                .andExpect(jsonPath("$.allowed").value(true));

        send(post(catalogPath + CATALOG_PREVIEW), CATALOG_UPDATE).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].change").value("UPDATE")).andExpect(jsonPath("$[1].change").value("CREATE"));
        send(post(catalogPath + CATALOG_IMPORT), CATALOG_UPDATE).andExpect(status().isOk());
        send(post(catalogPath + CATALOG_PREVIEW), CATALOG_UPDATE).andExpect(jsonPath("$[0].change").value("UNCHANGED"))
                .andExpect(jsonPath("$[1].change").value("UNCHANGED"));
        send(get(catalogPath), null).andExpect(jsonPath("$[0].permissionIds[0]").value(buttonOne))
                .andExpect(jsonPath("$[1].code").value(SECOND_OPERATION.code()));
        send(get(userApplicationPath(a1) + API_DECISION).param("operation", APPROVE_ORDER.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));
        send(delete(catalogPath + "/" + operation), null).andExpect(status().isConflict());
    }
}
