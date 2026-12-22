package com.melonhub.rbac.requirements.nfr_reliability;

import static com.melonhub.rbac.service.port.common.AuthorizationCache.ENTRY_TTL_SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.service.port.common.AuthorizationCache.Status;
import com.melonhub.rbac.service.port.common.ReadModels.Snapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R38_StaleReadTicketCannotRefillLiveGenerationIntegrationTest extends R38_CacheGenerationIntegrationFixture {
    @Test
    @DisplayName("R38 撤权期间禁止回填，撤权前的读票只可写入旧代")
    void staleReadTicketCannotRefillLiveGeneration() throws Exception {
        var beforeRevoke = writableTicket(cache);
        Snapshot allowed = permissionSnapshot();
        assertThat(allowed.permissions().loginAllowed()).isTrue();
        String stalePayload = mapper.writeValueAsString(allowed);

        revokeDuringTransaction(() -> {
            var whileWriting = cache.globalPermissions(u1, a1);
            assertThat(whileWriting.status()).isEqualTo(Status.MISS);
            assertThat(whileWriting.storeKey()).isNull();
        });

        try {
            cache.store(beforeRevoke.storeKey(), stalePayload, ENTRY_TTL_SECONDS);
            assertThat(redis.opsForValue().get(beforeRevoke.storeKey())).isEqualTo(stalePayload);
            assertThat(writableTicket(cache).storeKey()).isNotEqualTo(beforeRevoke.storeKey());
            assertThat(authorization.effectivePermissions(u1, a1).loginAllowed()).isFalse();

            var denied = permissionRegion(cache).get(permissionKey(), Snapshot.class);
            assertThat(denied).isNotNull();
            assertThat(denied.permissions().loginAllowed()).isFalse();
        } finally {
            redis.delete(beforeRevoke.storeKey());
        }
    }
}
