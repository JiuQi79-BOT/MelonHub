package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.melonhub.rbac.cache.PermissionCache;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

class R28_DisabledCacheNeverTouchesRedisUnitTest extends R28_PermissionCacheOutageUnitFixture {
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
