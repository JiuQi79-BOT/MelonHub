package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_ApplicationsCanHoldSeveralKeysWithExpiryAndRevocationIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R4 单软件支持多密钥独立有效期与吊销")
    @Test
    void applicationsCanHoldSeveralKeysWithExpiryAndRevocation() throws Exception {
        Map<String, Object> second = r.createKey(a1, new Requests.ApiKey("second", 30), "test");
        String key = (String) second.get("apiKey");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isOk());
        long first = ((Number) r.keys(a1).stream().filter(k -> "默认密钥".equals(k.get("name"))).findFirst().orElseThrow().get("id")).longValue();
        r.revokeKey(a1, first, "test");
        assertThatThrownBy(() -> r.revokeKey(a1, first, "test")).isInstanceOf(ApiException.class);
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isOk());
        assertThat(r.keys(a1)).extracting(k -> k.get("status")).containsExactly("ACTIVE", "REVOKED");
        db.update("UPDATE application_keys SET expires_at=DATE_SUB(CURRENT_TIMESTAMP,INTERVAL 1 SECOND) WHERE id=?", second.get("id"));
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isUnauthorized());
    }
}
