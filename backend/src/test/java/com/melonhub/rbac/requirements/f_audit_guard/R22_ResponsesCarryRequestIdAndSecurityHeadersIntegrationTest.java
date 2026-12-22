package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R22 独立用例。 */
class R22_ResponsesCarryRequestIdAndSecurityHeadersIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @DisplayName("R22 响应统一携带 X-Request-Id 与安全响应头")
    @Test
    void responsesCarryRequestIdAndSecurityHeaders() throws Exception {
        mvc.perform(get("/api/health").header("X-Request-Id", "trace-12345678"))
                .andExpect(header().string("X-Request-Id", "trace-12345678"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/admin/users").header("X-Request-Id", "bad id with spaces"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.requestId").exists())
                .andExpect(header().string("X-Request-Id", org.hamcrest.Matchers.not("bad id with spaces")));
    }
}
