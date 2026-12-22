package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_RequestLimitIsEnforcedPerApplicationIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R3 应用速率达到下限后拒绝超额请求，其他应用的零限额持续接受")
    @Test void requestLimitIsEnforcedPerApplication() throws Exception {
        JsonNode limited = createApp(APP);
        JsonNode unrestricted = createApp(OTHER);
        call(put(appPath(limited.path("id").asLong()) + RATE), new Requests.RateLimitUpdate(1), OK);
        call(put(appPath(unrestricted.path("id").asLong()) + RATE), new Requests.RateLimitUpdate(0), OK);
        String limitedKey = limited.path("apiKey").asText();
        String unrestrictedKey = unrestricted.path("apiKey").asText();
        usingKey(BUSINESS, limitedKey, OK);
        boolean rejected = false;
        for (int attempt = 0; attempt < RATE_PROBE_ATTEMPTS; attempt++) {
            var response = mvc.perform(get(BUSINESS).header(API_KEY, limitedKey)).andReturn().getResponse();
            assertThat(response.getStatus()).isIn(OK, RATE_REJECTED);
            if (response.getStatus() == RATE_REJECTED) {
                assertThat(mapper.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("RATE_LIMITED");
                rejected = true;
            }
            usingKey(BUSINESS, unrestrictedKey, OK);
        }
        assertThat(rejected).isTrue();
    }
}
