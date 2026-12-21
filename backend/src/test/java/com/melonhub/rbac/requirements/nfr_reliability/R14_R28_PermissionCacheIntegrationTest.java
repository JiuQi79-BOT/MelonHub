package com.melonhub.rbac.requirements.nfr_reliability;

import java.util.Map;

import com.melonhub.rbac.service.structured.cache.StructuredReads;
import com.melonhub.rbac.cache.EpochCacheManager;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.service.structured.authorization.StructuredAuthorizationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.beans.factory.annotation.Value;

/**
 * Runs without a test transaction so writes really commit and the Redis generation protocol is exercised end
 * to end. All rows it creates are removed afterwards.
 * 对应需求：R3、R4、R14、R28（见 doc/requirements.md）。
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class R14_R28_PermissionCacheIntegrationTest {
    private static final String ACTOR = "cache-test";
    @Autowired RbacUseCase r;
    @Autowired AuthUseCase auth;
    @Autowired AuthorizationUseCase authorization;
    @Autowired WebhookUseCase webhooks;
    @Autowired PermissionCache cache;
    @Autowired MeterRegistry metrics;
    @Autowired JdbcTemplate db;
    @Autowired StringRedisTemplate redis;
    @Autowired AuthorizationDao authorizationDao;
    @Autowired IdentityDao identityDao;
    @Autowired RbacDao rbacDao;
    @Autowired ObjectMapper mapper;
    @Autowired PlatformTransactionManager transactions;
    @Value("${melonhub.cache.prefix}") String cachePrefix;
    long d1, d2, a1, u1;
    String external, key;

    @BeforeEach void fixture() {
        assumeFalse("DISABLED".equals(cache.health()), "Redis cache is disabled by configuration");
        assertThat(cache.health()).as("Redis must be running for cache tests").isEqualTo("UP");
        String suffix = Credentials.token().substring(0, 12);
        external = "cache-" + suffix;
        d1 = r.department(new Requests.Department("Cache One", "c1-" + suffix), null, ACTOR);
        d2 = r.department(new Requests.Department("Cache Two", "c2-" + suffix), null, ACTOR);
        Map<String, Object> app = r.application(new Requests.Application("Cache App", "ca-" + suffix, ""), ACTOR);
        a1 = ((Number) app.get("id")).longValue();
        key = (String) app.get("apiKey");
        u1 = r.user(new Requests.User("Cache User", external, "", List.of(d1, d2)), null, ACTOR);
    }

    @AfterEach void cleanup() {
        db.update("DELETE FROM users WHERE id=?", u1);
        db.update("DELETE FROM applications WHERE id=?", a1);
        db.update("DELETE FROM departments WHERE id IN (?,?)", d1, d2);
        db.update("DELETE FROM audit_events WHERE actor=? OR application_id=?", ACTOR, a1);
    }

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

    private double count(String kind, String result) {
        Counter counter = metrics.find("melonhub.cache.lookups").tags("kind", kind, "result", result).counter();
        return counter == null ? 0 : counter.count();
    }

    @DisplayName("R28 修改全局角色使所有受影响应用进入新缓存代")
    @Test void updatingGlobalRoleInvalidatesBothApplicationGenerations() {
        Map<String, Object> second = r.application(new Requests.Application("Second Cache App", "second-" + external, ""), ACTOR);
        long secondApp = ((Number) second.get("id")).longValue();
        String secondKey = (String) second.get("apiKey");
        Long roleId = null;
        try {
            PermissionInput login = new PermissionInput(null, "login", "登录", PermissionKind.LOGIN, null, 0, true);
            long firstPermission = authorization.savePermission(a1, null, login, ACTOR).id();
            long secondPermission = authorization.savePermission(secondApp, null, login, ACTOR).id();
            String code = "global-" + external;
            Set<Long> permissions = Set.of(firstPermission, secondPermission);
            roleId = authorization.saveRole(null, new RoleInput(code, "跨应用岗位", "", true, Set.of(), permissions), ACTOR).id();

            auth.application(key);
            auth.application(secondKey);
            // 首次读写入密钥索引，第二次读才填充密钥判定缓存。
            auth.application(key);
            auth.application(secondKey);
            double hits = count("apikey", "hit");
            auth.application(key);
            auth.application(secondKey);
            assertThat(count("apikey", "hit") - hits).isGreaterThanOrEqualTo(2);

            authorization.saveRole(roleId, new RoleInput(code, "跨应用岗位", "", false, Set.of(), permissions), ACTOR);
            double misses = count("apikey", "miss");
            assertThat(auth.application(key).applicationId()).isEqualTo(a1);
            assertThat(auth.application(secondKey).applicationId()).isEqualTo(secondApp);
            assertThat(count("apikey", "miss") - misses).isGreaterThanOrEqualTo(2);
        } finally {
            if (roleId != null) db.update("DELETE FROM global_roles WHERE id=?", roleId);
            db.update("DELETE FROM application_permissions WHERE application_id IN (?,?)", a1, secondApp);
            db.update("DELETE FROM applications WHERE id=?", secondApp);
        }
    }

    @DisplayName("R3/R4/R28 吊销密钥或停用软件后缓存密钥立即失效")
    @Test void revokedOrDisabledApiKeysStopWorkingImmediately() {
        double hits = count("apikey", "hit");
        for (int i = 0; i < 3; i++) assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        assertThat(count("apikey", "hit") - hits).isGreaterThanOrEqualTo(1);
        r.applicationStatus(a1, false, ACTOR);
        assertThatThrownBy(() -> auth.application(key)).isInstanceOf(ApiException.class);
        r.applicationStatus(a1, true, ACTOR);
        assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        long id = ((Number) r.keys(a1).get(0).get("id")).longValue();
        r.revokeKey(a1, id, ACTOR);
        assertThatThrownBy(() -> auth.application(key)).isInstanceOf(ApiException.class);
    }

    /** 将第二个 Redis 客户端绑定到独立的 Spring Cache 代理，模拟另一实例。 */
    private StructuredReads reads(PermissionCache backend) {
        org.springframework.cache.interceptor.CacheInterceptor advice = new org.springframework.cache.interceptor.CacheInterceptor();
        advice.setCacheManager(new EpochCacheManager(backend, mapper));
        advice.setCacheOperationSource(new org.springframework.cache.annotation.AnnotationCacheOperationSource());
        advice.afterPropertiesSet();
        advice.afterSingletonsInstantiated();
        org.springframework.aop.framework.ProxyFactory factory = new org.springframework.aop.framework.ProxyFactory(new StructuredReads());
        factory.addAdvice(advice);
        return (StructuredReads) factory.getProxy();
    }
}
