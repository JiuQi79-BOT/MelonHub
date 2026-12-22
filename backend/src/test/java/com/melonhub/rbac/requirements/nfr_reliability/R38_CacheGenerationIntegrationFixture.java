package com.melonhub.rbac.requirements.nfr_reliability;

import static com.melonhub.rbac.service.port.common.MelonHubCacheNames.USER_PERMISSIONS;
import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.cache.EpochCacheManager;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.service.port.common.AuthorizationCache.Lookup;
import com.melonhub.rbac.service.port.common.AuthorizationCache.Status;
import com.melonhub.rbac.service.port.common.ReadModels.Snapshot;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.cache.Cache;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** R38 uses a committed grant and actual Redis scripts, then removes the test resources. */
abstract class R38_CacheGenerationIntegrationFixture extends R14_R28_PermissionCacheIntegrationFixture {
    protected static final String ROLE_NAME = "缓存代标记测试角色", ROLE_PREFIX = "r38-role-";
    protected static final String ISOLATED_PREFIX = "r38-recovery:", EPOCH = "epoch";
    protected static final String REDIS_UNAVAILABLE = "test Redis client disconnected", CACHE_RECOVERING = "RECOVERING";
    protected static final long INITIAL_EPOCH = 41L;
    protected static final Duration RECOVERY_TIMEOUT = Duration.ofSeconds(15);
    protected static final Duration EPOCH_TTL = Duration.ofMinutes(2);
    private static final String ROLE_GRANTS_DELETE = "DELETE FROM global_role_grants WHERE role_id=?";
    private static final String ROLE_DELETE = "DELETE FROM global_roles WHERE id=?";
    private static final String PERMISSION_DELETE = "DELETE FROM application_permissions WHERE id=?";

    protected final SimpleMeterRegistry localMetrics = new SimpleMeterRegistry();
    protected String isolatedPrefix;
    protected long roleId;
    private long permissionId;

    @BeforeEach void activeGrant() {
        isolatedPrefix = cachePrefix + ISOLATED_PREFIX + external + ":";
        permissionId = authorization.savePermission(a1, null, LOGIN_PERMISSION, ACTOR).id();
        roleId = authorization.saveRole(null, new RoleInput(
                ROLE_PREFIX + external, ROLE_NAME, "", true, Set.of(), Set.of(permissionId)), ACTOR).id();
        authorization.grant(u1, roleId, new GrantInput(null), ACTOR);
    }

    @AfterEach void removeGrantFixture() {
        if (roleId > 0) {
            db.update(ROLE_GRANTS_DELETE, roleId);
            db.update(ROLE_DELETE, roleId);
        }
        if (permissionId > 0) db.update(PERMISSION_DELETE, permissionId);
        if (isolatedPrefix != null) {
            var keys = new ArrayList<String>();
            try (var matches = redis.scan(ScanOptions.scanOptions().match(isolatedPrefix + "*").build())) {
                matches.forEachRemaining(keys::add);
            }
            if (!keys.isEmpty()) redis.delete(keys);
        }
        localMetrics.close();
    }

    protected void revokeDuringTransaction(Runnable beforeCommit) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            authorization.revoke(u1, roleId, PLATFORM_OPERATOR);
            beforeCommit.run();
        });
    }

    protected PermissionCache isolatedCache(StringRedisTemplate client) {
        return new PermissionCache(client, localMetrics, true, isolatedPrefix);
    }

    protected Cache permissionRegion(PermissionCache instance) {
        return new EpochCacheManager(instance, mapper).getCache(USER_PERMISSIONS);
    }

    protected Snapshot permissionSnapshot() {
        return new Snapshot(authorization.effectivePermissions(u1, a1), null);
    }

    protected String permissionKey() { return u1 + ":" + a1; }

    protected Lookup writableTicket(PermissionCache instance) {
        Lookup ticket = instance.globalPermissions(u1, a1);
        assertThat(ticket.status()).isEqualTo(Status.MISS);
        assertThat(ticket.storeKey()).isNotBlank();
        return ticket;
    }
}
