package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R22_SecurityFilterChainAllowsConfiguredCorsPreflightIntegrationTest
        extends R22_ApiGuardSecurityIntegrationFixture {

    /** 跨域预检先于令牌认证处理，实际请求仍由安全过滤链和用例校验。 */
    @Test
    @DisplayName("R22 安全过滤链允许已配置来源的 CORS 预检")
    void configuredCorsPreflightReachesTheApplication() throws Exception {
        mvc.perform(options(USERS)
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization,X-Request-Id"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("GET")));
    }
}
