package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_KeyRotationRejectsOldKeyImmediatelyIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R4 轮换吊销本应用全部旧密钥，并保留其他应用密钥")
    @Test void keyRotationRejectsOldKeyImmediately() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        String second = addKey(app, PERMANENT).path("apiKey").asText();
        String other = addKey(a2, new Requests.ApiKey(FOREIGN_KEY, null)).path("apiKey").asText();
        String fresh = call(post(appPath(app) + ROTATE), null, OK).path("apiKey").asText();
        usingKey(BUSINESS, created.path("apiKey").asText(), UNAUTHORIZED);
        usingKey(BUSINESS, second, UNAUTHORIZED);
        usingKey(BUSINESS, fresh, OK);
        usingKey(BUSINESS, other, OK);
        assertThat(keyStatuses(app)).containsExactlyInAnyOrder("ACTIVE", "REVOKED", "REVOKED");
    }
}
