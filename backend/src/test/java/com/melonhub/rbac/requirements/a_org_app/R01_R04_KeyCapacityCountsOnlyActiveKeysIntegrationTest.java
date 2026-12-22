package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_KeyCapacityCountsOnlyActiveKeysIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R4 默认密钥计入十个有效密钥上限，吊销及到期均释放名额")
    @Test void keyCapacityCountsOnlyActiveKeys() throws Exception {
        JsonNode created = createApp(APP);
        long app = created.path("id").asLong();
        long expiring = addKey(app, EXPIRING_KEYS.get(0)).path("id").asLong();
        for (int count = 2; count < ACTIVE_KEYS_MAXIMUM; count++) addKey(app, PERMANENT);
        String keys = appPath(app) + KEYS;
        assertThat(keyStatuses(app)).hasSize(ACTIVE_KEYS_MAXIMUM).containsOnly("ACTIVE");
        call(post(keys), PERMANENT, CONFLICT);
        call(delete(keys + "/" + created.path("keyId").asLong()), null, OK);
        addKey(app, PERMANENT);
        call(post(keys), PERMANENT, CONFLICT);
        db.update(EXPIRE_KEY, expiring);
        addKey(app, PERMANENT);
        assertThat(keyStatuses(app).stream().filter("ACTIVE"::equals).count()).isEqualTo(ACTIVE_KEYS_MAXIMUM);
        call(post(keys), PERMANENT, CONFLICT);
    }
}
