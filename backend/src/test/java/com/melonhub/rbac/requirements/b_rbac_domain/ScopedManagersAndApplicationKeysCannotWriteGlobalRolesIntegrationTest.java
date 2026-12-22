package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ScopedManagersAndApplicationKeysCannotWriteGlobalRolesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void scopedManagersAndApplicationKeysCannotWriteGlobalRoles() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        String key = (String) r.createKey(a1, new Requests.ApiKey(SCOPED_TEST_KEY_NAME, null), ACTOR).get("apiKey");
        RoleInput body = new RoleInput(SCOPED_ROLE_CODE, SCOPED_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of(buttonOne));
        mvc.perform(put(ROLES + "/" + role).header(AUTHORIZATION_HEADER, scoped)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isForbidden());
        mvc.perform(get(BUSINESS_DEPARTMENTS).header(APPLICATION_KEY_HEADER, key)).andExpect(status().isOk());
        mvc.perform(put(ROLES + "/" + role).header(APPLICATION_KEY_HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isUnauthorized());
    }
}
