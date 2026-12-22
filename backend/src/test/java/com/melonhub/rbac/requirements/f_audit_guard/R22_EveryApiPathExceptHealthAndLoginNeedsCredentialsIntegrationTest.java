package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R22_EveryApiPathExceptHealthAndLoginNeedsCredentialsIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @DisplayName("R22 除健康检查与登录外所有 /api 路径默认拒绝未认证请求")
    @Test void everyApiPathExceptHealthAndLoginNeedsCredentials() throws Exception {
        for (String path : PROTECTED_ROUTES) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(HEALTH)).andExpect(status().isOk());
    }
}
