package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.melonhub.rbac.service.port.common.AuthorizationCache.Status;
import com.melonhub.rbac.service.port.common.ReadModels.Snapshot;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

class R38_RedisRecoveryAdvancesEpochBeforeHotReadsIntegrationTest extends R38_CacheGenerationIntegrationFixture {
    @Test
    @DisplayName("R38 Redis 恢复后先推进 epoch，再允许跨实例热读")
    void redisRecoveryAdvancesEpochBeforeHotReads() {
        var disconnected = new AtomicBoolean();
        RedisConnectionFactory delegate = Objects.requireNonNull(redis.getConnectionFactory());
        RedisConnectionFactory switchable = mock(RedisConnectionFactory.class, delegatesTo(delegate));
        doAnswer(call -> {
            if (disconnected.get()) throw new RedisConnectionFailureException(REDIS_UNAVAILABLE);
            return delegate.getConnection();
        }).when(switchable).getConnection();
        var writer = isolatedCache(new StringRedisTemplate(switchable));
        var reader = isolatedCache(redis);
        var writerRegion = permissionRegion(writer);
        var readerRegion = permissionRegion(reader);
        String epochKey = isolatedPrefix + EPOCH;
        String initialEpoch = Long.toString(INITIAL_EPOCH);
        redis.opsForValue().set(epochKey, initialEpoch, EPOCH_TTL);
        String oldKey = writableTicket(reader).storeKey();

        assertThat(readerRegion.get(permissionKey(), this::permissionSnapshot).permissions().loginAllowed()).isTrue();
        assertThat(reader.globalPermissions(u1, a1).status()).isEqualTo(Status.HIT);

        revokeDuringTransaction(() -> {
            disconnected.set(true);
            writer.touchUser(u1);
            assertThat(writer.globalPermissions(u1, a1).status()).isEqualTo(Status.BYPASS);
            disconnected.set(false);
            assertThat(writer.health()).isEqualTo(CACHE_RECOVERING);
            assertThat(redis.opsForValue().get(epochKey)).isEqualTo(initialEpoch);
        });
        assertThat(redis.opsForValue().get(epochKey)).isEqualTo(initialEpoch);
        assertThat(reader.globalPermissions(u1, a1).status()).isEqualTo(Status.HIT);

        await().atMost(RECOVERY_TIMEOUT).untilAsserted(() -> {
            writer.recover();
            assertThat(redis.opsForValue().get(epochKey)).isEqualTo(Long.toString(INITIAL_EPOCH + 1));
        });
        assertThat(writer.reactiveReady()).isTrue();
        assertThat(redis.opsForValue().get(oldKey)).isNotNull();
        assertThat(writableTicket(reader).storeKey()).isNotEqualTo(oldKey);
        assertThat(writerRegion.get(permissionKey(), this::permissionSnapshot).permissions().loginAllowed()).isFalse();

        var cached = readerRegion.get(permissionKey(), Snapshot.class);
        assertThat(cached).isNotNull();
        assertThat(cached.permissions().loginAllowed()).isFalse();
        assertThat(reader.globalPermissions(u1, a1).status()).isEqualTo(Status.HIT);
    }
}
