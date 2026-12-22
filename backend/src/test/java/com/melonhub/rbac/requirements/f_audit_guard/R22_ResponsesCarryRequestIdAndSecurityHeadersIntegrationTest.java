package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R22_ResponsesCarryRequestIdAndSecurityHeadersIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @DisplayName("R22 响应统一携带 X-Request-Id 与安全响应头")
    @Test void responsesCarryRequestIdAndSecurityHeaders() throws Exception {
        mvc.perform(get(HEALTH).header(TRACE, ACCEPTABLE))
                .andExpect(header().string(TRACE, ACCEPTABLE))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(USERS).header(TRACE, UNSAFE))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.requestId").exists())
                .andExpect(header().string(TRACE, org.hamcrest.Matchers.not(UNSAFE)));
    }
}
