package com.melonhub.rbac.requirements.a_org_app;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_AdminAndBusinessEndpointsRequireDistinctCredentialsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R4 控制台会话与业务 API Key 严格隔离")
    @Test void adminAndBusinessEndpointsRequireDistinctCredentials() throws Exception {
        String key = createApp(APP).path("apiKey").asText();
        exchange(get(USERS), null, UNAUTHORIZED);
        exchange(get(USERS).header(API_KEY, key), null, UNAUTHORIZED);
        call(get(BUSINESS), null, UNAUTHORIZED);
        usingKey(BUSINESS, key, OK);
    }
}
