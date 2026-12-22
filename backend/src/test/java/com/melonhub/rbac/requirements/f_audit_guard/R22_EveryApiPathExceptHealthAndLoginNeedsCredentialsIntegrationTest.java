package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R22 独立用例。 */
class R22_EveryApiPathExceptHealthAndLoginNeedsCredentialsIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @DisplayName("R22 除健康检查与登录外所有 /api 路径默认拒绝未认证请求")
    @Test
    void everyApiPathExceptHealthAndLoginNeedsCredentials() throws Exception {
        mvc.perform(get("/api/anything")).andExpect(status().isUnauthorized());
        mvc.perform(get("/API/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/health")).andExpect(status().isOk());
    }
}
