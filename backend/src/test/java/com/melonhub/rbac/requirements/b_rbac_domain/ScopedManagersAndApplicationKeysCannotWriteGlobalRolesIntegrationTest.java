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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class ScopedManagersAndApplicationKeysCannotWriteGlobalRolesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void scopedManagersAndApplicationKeysCannotWriteGlobalRoles() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        String key = (String) r.createKey(a1, new Requests.ApiKey("验证应用密钥", null), "test").get("apiKey");
        RoleInput body = new RoleInput("scoped", "尝试越界修改", "", true, Set.of(), Set.of(buttonOne));
        mvc.perform(put(AUTHORIZATION + "/roles/" + role).header("Authorization", scoped)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isOk());
        mvc.perform(put(AUTHORIZATION + "/roles/" + role).header("X-API-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isUnauthorized());
    }
}
