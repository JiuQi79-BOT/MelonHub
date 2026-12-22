package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.cache.PermissionCache;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class R28_WritesProceedAndLookupsFallBackToTheDatabaseWhileRedisIsDownUnitTest extends R28_PermissionCacheOutageUnitFixture {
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
}
