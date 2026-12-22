package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class R22_RequestIdLimitsAndTraceCorrelationIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @Test
    void requestIdLimitsAndUnauthorizedResponsesPreserveTraceCorrelation() throws Exception {
        for (String supplied : ACCEPTED_TRACE_IDS) {
            mvc.perform(get(USERS).header(TRACE, supplied))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(TRACE, supplied))
                    .andExpect(header().string("Content-Security-Policy", SECURITY_POLICY))
                    .andExpect(jsonPath("$.requestId").value(supplied));
        }

        for (String supplied : REPLACED_TRACE_IDS) {
            var response = mvc.perform(get(USERS).header(TRACE, supplied))
                    .andExpect(status().isUnauthorized()).andReturn().getResponse();
            String generated = response.getHeader(TRACE);
            assertThat(UUID.fromString(generated).toString()).isEqualTo(generated);
            assertThat(generated).isNotEqualTo(supplied);
            assertThat(mapper.readTree(response.getContentAsByteArray()).required("requestId").asText()).isEqualTo(generated);
        }
    }
}
