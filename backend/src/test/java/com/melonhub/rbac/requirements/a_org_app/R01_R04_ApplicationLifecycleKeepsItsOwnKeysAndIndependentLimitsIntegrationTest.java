package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_ApplicationLifecycleKeepsItsOwnKeysAndIndependentLimitsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R3 新应用生成一次性密钥，资料、限额及启停只作用于对应应用")
    @Test void applicationLifecycleKeepsItsOwnKeysAndIndependentLimits() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        String key = created.path("apiKey").asText();
        assertThat(key).isNotBlank();
        assertThat(item(appPath(app) + KEYS, created.path("keyId").asLong()).has("apiKey")).isFalse();
        JsonNode sibling = createApp(OTHER);
        long otherApp = sibling.path("id").asLong();
        String otherKey = sibling.path("apiKey").asText();
        String appPath = appPath(app);
        call(put(appPath), new Requests.Application(UPDATED, EDITED + suffix, DETAIL, OWNER), OK);
        JsonNode row = item(APPS, app);
        assertThat(row.path("name").asText()).isEqualTo(UPDATED);
        assertThat(row.path("code").asText()).isEqualTo(EDITED + suffix);
        assertThat(row.path("description").asText()).isEqualTo(DETAIL);
        assertThat(row.path("owner").asText()).isEqualTo(OWNER);
        for (Integer limit : LIMITS) {
            call(put(appPath + RATE), new Requests.RateLimitUpdate(limit), OK);
            JsonNode saved = item(APPS, app).required("rateLimit");
            if (limit == null) assertThat(saved.isNull()).isTrue();
            else assertThat(saved.intValue()).isEqualTo(limit);
            assertThat(item(APPS, otherApp).required("rateLimit").isNull()).isTrue();
        }

        call(patch(appPath + STATUS), DISABLED, OK);
        assertThat(item(APPS, app).path("enabled").asBoolean()).isFalse();
        usingKey(BUSINESS, key, UNAUTHORIZED);
        usingKey(BUSINESS, otherKey, OK);
        call(patch(appPath + STATUS), ENABLED, OK);
        assertThat(item(APPS, app).path("enabled").asBoolean()).isTrue();
        usingKey(BUSINESS, key, OK);
        call(delete(appPath), null, OK);
        assertThat(ids(view(APPS))).doesNotContain(app);
        usingKey(BUSINESS, key, UNAUTHORIZED);
        usingKey(BUSINESS, otherKey, OK);
    }
}
