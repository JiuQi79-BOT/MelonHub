package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.GlobalRateLimiter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R29（见 doc/requirements.md）。 */
class R29_GlobalRateLimiterAndHealthIntegrationTest extends GovernanceIntegrationSupport {

    private static final String BUCKET = "test", OTHER = "other", PREFIX = "test:cross-instance:";
    private static final int LIMIT = 2, SECONDS = 3600, RANDOM_LENGTH = 12;
    private static final String HEALTH = "/api/health";
    @Autowired StringRedisTemplate redis;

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

    @DisplayName("R29 健康检查接口准确回报数据库与缓存状态")
    @Test void healthReportsDatabaseAndCache() throws Exception {
        mvc.perform(get(HEALTH)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP")).andExpect(jsonPath("$.cache").exists()).andExpect(jsonPath("$.model").value("RBAC2"));
    }
}
