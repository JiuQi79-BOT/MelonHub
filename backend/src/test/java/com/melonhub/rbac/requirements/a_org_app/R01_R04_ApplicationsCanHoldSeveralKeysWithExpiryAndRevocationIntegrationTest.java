package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_ApplicationsCanHoldSeveralKeysWithExpiryAndRevocationIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R4 密钥可独立过期、吊销，应用间不能互相吊销")
    @Test void applicationsCanHoldSeveralKeysWithExpiryAndRevocation() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        long defaultId = created.path("keyId").asLong();
        String first = created.path("apiKey").asText();
        for (Requests.ApiKey request : EXPIRING_KEYS) {
            JsonNode key = addKey(app, request);
            assertThat(key.required("expiresAt").asText()).isNotBlank();
            usingKey(BUSINESS, key.path("apiKey").asText(), OK);
            db.update(EXPIRE_KEY, key.path("id").asLong());
            usingKey(BUSINESS, key.path("apiKey").asText(), UNAUTHORIZED);
        }
        call(delete(appPath(a2) + KEYS + "/" + defaultId), null, MISSING);
        usingKey(BUSINESS, first, OK);
        String path = appPath(app) + KEYS + "/" + defaultId;
        call(delete(path), null, OK);
        call(delete(path), null, CONFLICT);
        usingKey(BUSINESS, first, UNAUTHORIZED);
        assertThat(keyStatuses(app)).containsExactlyInAnyOrder("EXPIRED", "EXPIRED", "REVOKED");
    }
}
