package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** R18、R19 独立用例。 */
class R18_R19_AuditorCanReadButNotWriteIntegrationTest extends R18_R19_AdminBuiltInScopeIntegrationFixture {
    @DisplayName("R18 审计员仅可读所有视图不可执行任何写操作")
    @Test
    void auditorCanReadButNotWrite() throws Exception {
        String token = login(account(AdminPrincipal.AUDITOR, null));
        mvc.perform(get("/api/admin/users").header("Authorization", token)).andExpect(status().isOk()).andExpect(jsonPath("$.total").exists());
        mvc.perform(get("/api/admin/audit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/departments").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "x", "code", "x-" + suffix)))).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/authorization/applications/" + a1 + "/permissions").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", "登录", "code", "login", "kind", "LOGIN", "sortOrder", 0, "enabled", true)))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/accounts").header("Authorization", token)).andExpect(status().isForbidden());
    }
}
