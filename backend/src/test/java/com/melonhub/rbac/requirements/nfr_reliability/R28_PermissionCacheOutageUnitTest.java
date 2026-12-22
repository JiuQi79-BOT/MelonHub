package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.melonhub.rbac.cache.PermissionCache;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 对应需求：R28（见 doc/requirements.md）。 */
class R28_PermissionCacheOutageUnitTest {
    private static final RedisStandaloneConfiguration UNREACHABLE_REDIS = new RedisStandaloneConfiguration("127.0.0.1", 1);
    private static final Duration COMMAND_TIMEOUT = Duration.ofMillis(200);
    private static final String OUTAGE_PREFIX = "outage-test:", DISABLED_PREFIX = "disabled-test:";
    private static final String MISSING_KEY = "missing";
    private static final long USER = 1, APPLICATION = 2;

    @DisplayName("R28 Redis 宕机时写操作继续且查询自动熔断回退数据库")
    @Test void writesProceedAndLookupsFallBackToTheDatabaseWhileRedisIsDown() {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(UNREACHABLE_REDIS,
                LettuceClientConfiguration.builder().commandTimeout(COMMAND_TIMEOUT).build());
        factory.afterPropertiesSet();
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        try {
            PermissionCache cache = new PermissionCache(new StringRedisTemplate(factory), metrics, true, OUTAGE_PREFIX);
            assertThat(cache.globalPermissions(USER, APPLICATION).status()).isEqualTo(PermissionCache.Status.BYPASS);
            assertThat(cache.applicationKey(MISSING_KEY).status()).isEqualTo(PermissionCache.Status.BYPASS);
            TransactionSynchronizationManager.initSynchronization();
            try {
                assertThatCode(() -> { cache.touchUser(USER); cache.touchApplication(APPLICATION); cache.touchIdentity(); }).doesNotThrowAnyException();
                for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) sync.afterCommit();
                for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
            assertThat(cache.health()).isEqualTo("DOWN");
            assertThatCode(cache::recover).doesNotThrowAnyException();
            assertThat(cache.globalPermissions(USER, APPLICATION).status()).isEqualTo(PermissionCache.Status.BYPASS);
        } finally {
            metrics.close();
            factory.destroy();
        }
    }

    @DisplayName("R28 CACHE_ENABLED=false 关闭缓存时零触碰 Redis")
    @Test void disabledCacheNeverTouchesRedis() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        try {
            PermissionCache cache = new PermissionCache(redis, metrics, false, DISABLED_PREFIX);
            assertThat(cache.health()).isEqualTo("DISABLED");
            assertThat(cache.globalPermissions(USER, APPLICATION).status()).isEqualTo(PermissionCache.Status.BYPASS);
            assertThat(cache.applicationKey(MISSING_KEY).status()).isEqualTo(PermissionCache.Status.BYPASS);
            assertThatCode(() -> cache.touchUser(USER)).doesNotThrowAnyException();
            assertThatCode(cache::recover).doesNotThrowAnyException();
            verifyNoInteractions(redis);
        } finally {
            metrics.close();
        }
    }
}
