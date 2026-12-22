package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class R18_R19_AuditorCanReadButNotWriteIntegrationTest extends R18_R19_AdminBuiltInScopeIntegrationFixture {
    @DisplayName("R18 审计员仅可读所有视图不可执行任何写操作")
    @Test void auditorCanReadButNotWrite() throws Exception {
        String token = login(account(AdminPrincipal.AUDITOR, null));
        mvc.perform(get("/api/admin/users").header("Authorization", token)).andExpect(status().isOk()).andExpect(jsonPath("$.total").exists());
        mvc.perform(get("/api/admin/audit").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/departments").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.Department(DEPARTMENT_NAME, DEPARTMENT_PREFIX + suffix)))).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/authorization/applications/" + a1 + "/permissions").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(LOGIN_PERMISSION))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/accounts").header("Authorization", token)).andExpect(status().isForbidden());
    }
}
