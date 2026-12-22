package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.security.GlobalRateLimiter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/** 对应需求：R29（见 doc/requirements.md）。 */
class R29_GlobalRateLimiterUnitTest {
    private static final String LOGIN_BUCKET = "login", PREFIX = "rl-test:", REDIS_UNAVAILABLE = "down";
    private static final String SOURCE = "10.0.0.1", OTHER_SOURCE = "10.0.0.2";
    private static final int PER_WINDOW = 2, WINDOW_SECONDS = 60, UNLIMITED = 0;

    @DisplayName("R29 Redis 限流故障后 5 秒熔断退回本地令牌桶不逐请求重试")
    @Test void redisFailureFallsBackToTheLocalBucketWithoutRetryingRedisOnEveryRequest() {
        AtomicInteger calls = new AtomicInteger();
        StringRedisTemplate redis = new StringRedisTemplate() {
            @Override public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
                calls.incrementAndGet();
                throw new RedisConnectionFailureException(REDIS_UNAVAILABLE);
            }
        };
        GlobalRateLimiter limiter = new GlobalRateLimiter(redis, true, true, PREFIX);
        assertThat(limiter.tryAcquire(LOGIN_BUCKET, SOURCE, UNLIMITED, WINDOW_SECONDS)).isTrue();
        assertThat(calls).hasValue(0);
        assertThat(limiter.tryAcquire(LOGIN_BUCKET, SOURCE, PER_WINDOW, WINDOW_SECONDS)).isTrue();
        assertThat(limiter.tryAcquire(LOGIN_BUCKET, SOURCE, PER_WINDOW, WINDOW_SECONDS)).isTrue();
        assertThat(limiter.tryAcquire(LOGIN_BUCKET, SOURCE, PER_WINDOW, WINDOW_SECONDS)).isFalse();
        assertThat(limiter.tryAcquire(LOGIN_BUCKET, OTHER_SOURCE, PER_WINDOW, WINDOW_SECONDS)).isTrue();
        assertThat(calls).hasValue(1);
    }
}
