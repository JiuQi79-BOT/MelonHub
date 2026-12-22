package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import com.melonhub.rbac.service.structured.authorization.StructuredAuthorizationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class R14_R28_GlobalPermissionEntriesExpireAndInvalidateAcrossInstancesIntegrationTest extends R14_R28_PermissionCacheIntegrationFixture {
    @Test
    @DisplayName("V18 全局树权限缓存跨实例留存，改角色后两个应用失效且到期授权不沿用")
    void globalPermissionEntriesExpireAndInvalidateAcrossInstances() {
        long otherApp = ((Number) r.application(new Requests.Application(CROSS_INSTANCE_APP_NAME,
                CROSS_INSTANCE_APP_PREFIX + external, ""), ACTOR).get("id")).longValue();
        Long roleId = null;
        SimpleMeterRegistry localMetrics = new SimpleMeterRegistry();
        LettuceConnectionFactory unavailableRedis = new LettuceConnectionFactory(UNREACHABLE_REDIS,
                LettuceClientConfiguration.builder().commandTimeout(COMMAND_TIMEOUT).build());
        unavailableRedis.afterPropertiesSet();
        try {
            PermissionCache remoteCache = new PermissionCache(redis, localMetrics, true, cachePrefix);
            StructuredAuthorizationService reader = new StructuredAuthorizationService(authorizationDao, identityDao, identityDao, rbacDao, r, reads(remoteCache), webhooks, transactions);
            PermissionCache unreachableCache = new PermissionCache(new StringRedisTemplate(unavailableRedis), localMetrics, true, cachePrefix);
            StructuredAuthorizationService fallbackReader = new StructuredAuthorizationService(authorizationDao, identityDao, identityDao, rbacDao, r, reads(unreachableCache), webhooks, transactions);
            long p1 = authorization.savePermission(a1, null, LOGIN_PERMISSION, ACTOR).id();
            long p2 = authorization.savePermission(otherApp, null, LOGIN_PERMISSION, ACTOR).id();
            String code = CROSS_APPLICATION_ROLE_PREFIX + external;
            RoleInput enabled = new RoleInput(code, CROSS_APPLICATION_ROLE_NAME, "", true, Set.of(), Set.of(p1, p2));
            roleId = authorization.saveRole(null, enabled, ACTOR).id();
            authorization.grant(u1, roleId, new GrantInput(null), ACTOR);

            for (long app : List.of(a1, otherApp)) {
                assertThat(authorization.effectivePermissions(u1, app).loginAllowed()).isTrue();
                assertThat(reader.effectivePermissions(u1, app).loginAllowed()).isTrue();
            }
            assertThat(count(localMetrics, GLOBAL_PERMISSION, CACHE_HIT)).isEqualTo(APP_COUNT);
            assertThat(fallbackReader.effectivePermissions(u1, a1).loginAllowed()).isTrue();

            authorization.saveRole(roleId, new RoleInput(code, enabled.name(), "", false, Set.of(), enabled.permissionIds()), ACTOR);
            assertThat(reader.effectivePermissions(u1, a1).loginAllowed()).isFalse();
            assertThat(reader.effectivePermissions(u1, otherApp).loginAllowed()).isFalse();
            assertThat(count(localMetrics, GLOBAL_PERMISSION, CACHE_MISS)).isEqualTo(APP_COUNT);
            assertThat(fallbackReader.effectivePermissions(u1, a1).loginAllowed()).isFalse();
            assertThat(count(localMetrics, GLOBAL_PERMISSION, CACHE_BYPASS)).isEqualTo(APP_COUNT);

            authorization.saveRole(roleId, enabled, ACTOR);
            double hitsBeforeRevoke = count(localMetrics, GLOBAL_PERMISSION, CACHE_HIT);
            for (long app : List.of(a1, otherApp)) {
                assertThat(authorization.effectivePermissions(u1, app).loginAllowed()).isTrue();
                assertThat(reader.effectivePermissions(u1, app).loginAllowed()).isTrue();
            }
            assertThat(count(localMetrics, GLOBAL_PERMISSION, CACHE_HIT) - hitsBeforeRevoke).isEqualTo(APP_COUNT);
            authorization.revoke(u1, roleId, PLATFORM_OPERATOR);
            double missesBeforeRevoke = count(localMetrics, GLOBAL_PERMISSION, CACHE_MISS);
            for (long app : List.of(a1, otherApp)) {
                assertThat(reader.effectivePermissions(u1, app).loginAllowed()).isFalse();
                assertThat(fallbackReader.effectivePermissions(u1, app).loginAllowed()).isFalse();
            }
            assertThat(count(localMetrics, GLOBAL_PERMISSION, CACHE_MISS) - missesBeforeRevoke).isEqualTo(APP_COUNT);

            authorization.grant(u1, roleId, new GrantInput(Instant.now().plus(GRANT_LIFETIME)), ACTOR);
            for (long app : List.of(a1, otherApp)) assertThat(reader.effectivePermissions(u1, app).loginAllowed()).isTrue();
            org.awaitility.Awaitility.await().atMost(EXPIRATION_WAIT)
                    .until(() -> !reader.effectivePermissions(u1, a1).loginAllowed());
            assertThat(reader.effectivePermissions(u1, otherApp).loginAllowed()).isFalse();
        } finally {
            unavailableRedis.destroy();
            localMetrics.close();
            if (roleId != null) {
                db.update("DELETE FROM global_role_grants WHERE role_id=?", roleId);
                db.update("DELETE FROM global_roles WHERE id=?", roleId);
            }
            db.update("DELETE FROM application_permissions WHERE application_id IN (?,?)", a1, otherApp);
            db.update("DELETE FROM applications WHERE id=?", otherApp);
        }
    }
}
