package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class R18_R19_AccountManagementIsReservedForSuperAdministratorsIntegrationTest extends R18_R19_AdminBuiltInScopeIntegrationFixture {
    @DisplayName("R18 账号管理功能仅限授权管理员访问")
    @Test void accountManagementIsReservedForSuperAdministrators() throws Exception {
        String admin = login(account(AdminPrincipal.ADMIN, null));
        mvc.perform(get("/api/admin/accounts").header("Authorization", admin)).andExpect(status().isForbidden());
        String root = login(account(AdminPrincipal.SUPER_ADMIN, null));
        mvc.perform(get("/api/admin/accounts").header("Authorization", root)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/accounts").header("Authorization", root).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", SHORT_USER_PREFIX + suffix, "role", AdminPrincipal.ADMIN, "password", SHORT_PASSWORD)))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/accounts/" + auth.principal("super-admin-" + suffix).id()).header("Authorization", root).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("role", "ADMIN", "enabled", true)))).andExpect(status().isBadRequest());
    }
}
