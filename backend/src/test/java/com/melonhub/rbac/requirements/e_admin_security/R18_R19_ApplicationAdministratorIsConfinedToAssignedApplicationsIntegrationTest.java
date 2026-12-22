package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** R18、R19 独立用例。 */
class R18_R19_ApplicationAdministratorIsConfinedToAssignedApplicationsIntegrationTest extends R18_R19_AdminBuiltInScopeIntegrationFixture {
    @DisplayName("R19 软件管理员严格受限于被分配软件范围")
    @Test
    void applicationAdministratorIsConfinedToAssignedApplications() throws Exception {
        String token = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(jsonPath("$.applicationIds[0]").value(a1));
        mvc.perform(get("/api/admin/applications").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(a1));
        mvc.perform(post("/api/admin/authorization/applications/" + a1 + "/permissions").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", "登录", "code", "login", "kind", "LOGIN", "sortOrder", 0, "enabled", true)))).andExpect(status().isCreated());
        mvc.perform(post("/api/admin/authorization/applications/" + a2 + "/permissions").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("name", "登录", "code", "login", "kind", "LOGIN", "sortOrder", 0, "enabled", true)))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/authorization/applications/" + a2 + "/permissions").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/audit").param("applicationId", "" + a2).header("Authorization", token)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(post("/api/admin/applications/" + a2 + "/keys").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "k")))).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/applications/" + a1 + "/keys").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "k")))).andExpect(status().isOk()).andExpect(jsonPath("$.apiKey").exists());
        mvc.perform(post("/api/admin/departments").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "x", "code", "x-" + suffix)))).andExpect(status().isForbidden());
        mvc.perform(patch("/api/admin/applications/" + a1 + "/status").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false}")).andExpect(status().isForbidden());
    }
}
