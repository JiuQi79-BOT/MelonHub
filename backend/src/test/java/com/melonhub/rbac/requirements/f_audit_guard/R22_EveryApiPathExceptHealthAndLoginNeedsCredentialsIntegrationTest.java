package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class R22_EveryApiPathExceptHealthAndLoginNeedsCredentialsIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @DisplayName("R22 除健康检查与登录外所有 /api 路径默认拒绝未认证请求")
    @Test void everyApiPathExceptHealthAndLoginNeedsCredentials() throws Exception {
        for (String path : PROTECTED_ROUTES) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(HEALTH)).andExpect(status().isOk());
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/users").header("X-API-Key", "invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/console/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/console/me").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/console/login")).andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/admin/login").accept(MediaType.APPLICATION_JSON)).andExpect(status().isUnauthorized());
    }
}
