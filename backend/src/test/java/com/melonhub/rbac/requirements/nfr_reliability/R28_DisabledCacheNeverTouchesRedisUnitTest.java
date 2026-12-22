package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import com.melonhub.rbac.cache.PermissionCache;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

/** R28 独立用例。 */
class R28_DisabledCacheNeverTouchesRedisUnitTest extends R28_PermissionCacheOutageUnitFixture {
    @DisplayName("R28 CACHE_ENABLED=false 关闭缓存时零触碰 Redis")
    @Test
    void disabledCacheNeverTouchesRedis() {
        PermissionCache cache = new PermissionCache(new StringRedisTemplate(), new SimpleMeterRegistry(), false, "disabled-test:");
        assertThat(cache.health()).isEqualTo("DISABLED");
        assertThat(cache.globalPermissions(1, 2).status()).isEqualTo(PermissionCache.Status.BYPASS);
        assertThatCode(() -> cache.touchUser(1)).doesNotThrowAnyException();
    }
}
