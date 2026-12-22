package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_KeyRotationRejectsOldKeyImmediatelyIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R4 紧急轮换密钥后旧密钥立即失效")
    @Test
    void keyRotationRejectsOldKeyImmediately() throws Exception {
        String fresh = r.rotateKey(a1, "test");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", fresh)).andExpect(status().isOk());
    }
}
