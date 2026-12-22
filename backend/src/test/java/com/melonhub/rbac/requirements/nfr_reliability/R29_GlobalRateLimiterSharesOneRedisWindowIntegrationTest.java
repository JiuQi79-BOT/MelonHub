package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.GlobalRateLimiter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R29_GlobalRateLimiterSharesOneRedisWindowIntegrationTest extends R29_GlobalRateLimiterAndHealthIntegrationFixture {
    @DisplayName("R29 两个独立限流器通过 Redis 共享预算，其他应用、其他类别独立计数")
    @Test void globalRateLimiterSharesOneRedisWindow() {
        assumeFalse("DISABLED".equals(cacheHealth()), "cache disabled");
        String id = Credentials.token().substring(0, RANDOM_LENGTH);
        GlobalRateLimiter first = new GlobalRateLimiter(redis, true, true, PREFIX);
        GlobalRateLimiter second = new GlobalRateLimiter(redis, true, true, PREFIX);
        assertThat(first.tryAcquire(BUCKET, id, LIMIT, SECONDS)).isTrue();
        assertThat(second.tryAcquire(BUCKET, id, LIMIT, SECONDS)).isTrue();
        assertThat(first.tryAcquire(BUCKET, id, LIMIT, SECONDS)).isFalse();
        assertThat(second.tryAcquire(BUCKET, id, LIMIT, SECONDS)).isFalse();
        assertThat(second.tryAcquire(BUCKET, id + OTHER, LIMIT, SECONDS)).isTrue();
        assertThat(second.tryAcquire(OTHER, id, LIMIT, SECONDS)).isTrue();
        assertThat(first.status()).isEqualTo("GLOBAL");
    }
}
