package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.service.port.error.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R14_R28_RevokedOrDisabledApiKeysStopWorkingImmediatelyIntegrationTest extends R14_R28_PermissionCacheIntegrationFixture {
    @DisplayName("R3/R4/R28 吊销密钥或停用软件后缓存密钥立即失效")
    @Test void revokedOrDisabledApiKeysStopWorkingImmediately() {
        double hits = count(APPLICATION_KEY, CACHE_HIT);
        for (int i = 0; i < KEY_WARMUP_READS; i++) assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        assertThat(count(APPLICATION_KEY, CACHE_HIT) - hits).isGreaterThanOrEqualTo(1);
        r.applicationStatus(a1, false, ACTOR);
        assertThatThrownBy(() -> auth.application(key)).isInstanceOf(ApiException.class);
        r.applicationStatus(a1, true, ACTOR);
        assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        long id = ((Number) r.keys(a1).get(0).get("id")).longValue();
        r.revokeKey(a1, id, ACTOR);
        assertThatThrownBy(() -> auth.application(key)).isInstanceOf(ApiException.class);
    }
}
