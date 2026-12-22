package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import com.melonhub.rbac.security.Credentials;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R29 独立用例。 */
class R29_GlobalRateLimiterSharesOneRedisWindowIntegrationTest extends R29_GlobalRateLimiterAndHealthIntegrationFixture {
    @DisplayName("R29 跨实例全局限流经 Redis 共享同一时间窗口")
    @Test
    void globalRateLimiterSharesOneRedisWindow() {
        assumeFalse("DISABLED".equals(cacheHealth()), "cache disabled");
        String id = Credentials.token().substring(0, 8);
        assertThat(globalRateLimiter.tryAcquire("test", id, 2, 60)).isTrue();
        assertThat(globalRateLimiter.tryAcquire("test", id, 2, 60)).isTrue();
        assertThat(globalRateLimiter.tryAcquire("test", id, 2, 60)).isFalse();
    }
}
