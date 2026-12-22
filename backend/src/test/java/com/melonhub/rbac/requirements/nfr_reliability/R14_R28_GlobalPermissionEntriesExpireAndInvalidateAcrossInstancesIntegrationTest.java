package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import com.melonhub.rbac.service.structured.authorization.StructuredAuthorizationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** R14、R28 独立用例。 */
class R14_R28_GlobalPermissionEntriesExpireAndInvalidateAcrossInstancesIntegrationTest extends R14_R28_PermissionCacheIntegrationFixture {
    @Test
    @DisplayName("V18 全局树权限缓存跨实例留存，改角色后两个应用失效且到期授权不沿用")
    void globalPermissionEntriesExpireAndInvalidateAcrossInstances() {
        long otherApp = ((Number) r.application(new Requests.Application("跨实例缓存",
                "another-" + external, ""), ACTOR).get("id")).longValue();
        Long roleId = null;
        SimpleMeterRegistry localMetrics = new SimpleMeterRegistry();
        LettuceConnectionFactory unavailableRedis = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 1),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(200)).build());
        unavailableRedis.afterPropertiesSet();
        try {
            PermissionCache remoteCache = new PermissionCache(redis, localMetrics, true, cachePrefix);
            StructuredAuthorizationService reader = new StructuredAuthorizationService(authorizationDao, identityDao, identityDao, rbacDao, r, reads(remoteCache), webhooks, transactions);
            PermissionCache unreachableCache = new PermissionCache(new StringRedisTemplate(unavailableRedis), localMetrics, true, cachePrefix);
            StructuredAuthorizationService fallbackReader = new StructuredAuthorizationService(authorizationDao, identityDao, identityDao, rbacDao, r, reads(unreachableCache), webhooks, transactions);
            PermissionInput root = new PermissionInput(null, "login", "登录", PermissionKind.LOGIN, null, 0, true);
            long p1 = authorization.savePermission(a1, null, root, ACTOR).id();
            long p2 = authorization.savePermission(otherApp, null, root, ACTOR).id();
            String code = "role-" + external;
            RoleInput enabled = new RoleInput(code, "跨应用缓存角色", "", true, Set.of(), Set.of(p1, p2));
            roleId = authorization.saveRole(null, enabled, ACTOR).id();
            authorization.grant(u1, roleId, new GrantInput(null), ACTOR);

            for (long app : List.of(a1, otherApp)) {
                assertThat(authorization.effectivePermissions(u1, app).loginAllowed()).isTrue();
                assertThat(reader.effectivePermissions(u1, app).loginAllowed()).isTrue();
            }
            assertThat(localMetrics.get("melonhub.cache.lookups").tags("kind", "global", "result", "hit").counter().count()).isEqualTo(2);
            assertThat(fallbackReader.effectivePermissions(u1, a1).loginAllowed()).isTrue();

            authorization.saveRole(roleId, new RoleInput(code, enabled.name(), "", false, Set.of(), enabled.permissionIds()), ACTOR);
            assertThat(reader.effectivePermissions(u1, a1).loginAllowed()).isFalse();
            assertThat(reader.effectivePermissions(u1, otherApp).loginAllowed()).isFalse();
            assertThat(localMetrics.get("melonhub.cache.lookups").tags("kind", "global", "result", "miss").counter().count()).isEqualTo(2);
            assertThat(fallbackReader.effectivePermissions(u1, a1).loginAllowed()).isFalse();
            assertThat(localMetrics.get("melonhub.cache.lookups").tags("kind", "global", "result", "bypass").counter().count()).isEqualTo(2);

            authorization.saveRole(roleId, enabled, ACTOR);
            authorization.grant(u1, roleId, new GrantInput(Instant.now().plusSeconds(3)), ACTOR);
            assertThat(reader.effectivePermissions(u1, a1).loginAllowed()).isTrue();
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(6))
                    .until(() -> !reader.effectivePermissions(u1, a1).loginAllowed());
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
