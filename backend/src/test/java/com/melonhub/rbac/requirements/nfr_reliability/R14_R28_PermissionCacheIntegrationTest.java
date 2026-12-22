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
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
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
    private static final String USER_PREFIX = "cache-", USER_NAME = "Cache User";
    private static final String FIRST_DEPARTMENT_PREFIX = "c1-", SECOND_DEPARTMENT_PREFIX = "c2-";
    private static final String FIRST_DEPARTMENT_NAME = "Cache One", SECOND_DEPARTMENT_NAME = "Cache Two";
    private static final String PRIMARY_APP_PREFIX = "ca-", PRIMARY_APP_NAME = "Cache App";
    private static final String CROSS_INSTANCE_APP_PREFIX = "another-", CROSS_INSTANCE_APP_NAME = "跨实例缓存";
    private static final String SECOND_APP_PREFIX = "second-", SECOND_APP_NAME = "Second Cache App";
    private static final String CROSS_APPLICATION_ROLE_PREFIX = "role-", CROSS_APPLICATION_ROLE_NAME = "跨应用缓存角色";
    private static final String KEY_GENERATION_ROLE_PREFIX = "global-", KEY_GENERATION_ROLE_NAME = "跨应用岗位";
    private static final String CACHE_LOOKUPS = "melonhub.cache.lookups", APPLICATION_KEY = "apikey", GLOBAL_PERMISSION = "global";
    private static final String CACHE_HIT = "hit", CACHE_MISS = "miss", CACHE_BYPASS = "bypass";
    private static final String CACHE_DISABLED = "DISABLED", CACHE_UP = "UP";
    private static final PermissionInput LOGIN_PERMISSION = new PermissionInput(null, "login", "登录", PermissionKind.LOGIN, null, 0, true);
    private static final RedisStandaloneConfiguration UNREACHABLE_REDIS = new RedisStandaloneConfiguration("127.0.0.1", 1);
    private static final Duration COMMAND_TIMEOUT = Duration.ofMillis(200), GRANT_LIFETIME = Duration.ofSeconds(3);
    private static final Duration EXPIRATION_WAIT = Duration.ofSeconds(6);
    private static final int APP_COUNT = 2, KEY_WARMUP_READS = 3;
    private static final AdminPrincipal PLATFORM_OPERATOR = new AdminPrincipal(1L, ACTOR, ACTOR,
            AdminPrincipal.SUPER_ADMIN, AdminPrincipal.SUPER_ADMIN, Set.of(AdminFunction.AUTHORIZATION_ASSIGN), true,
            AdminPrincipal.MANAGER, true, Set.of(), true, Set.of());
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
        assumeFalse(CACHE_DISABLED.equals(cache.health()), "Redis cache is disabled by configuration");
        assertThat(cache.health()).as("Redis must be running for cache tests").isEqualTo(CACHE_UP);
        String suffix = Credentials.token().substring(0, 12);
        external = USER_PREFIX + suffix;
        d1 = r.department(new Requests.Department(FIRST_DEPARTMENT_NAME, FIRST_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        d2 = r.department(new Requests.Department(SECOND_DEPARTMENT_NAME, SECOND_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        Map<String, Object> app = r.application(new Requests.Application(PRIMARY_APP_NAME, PRIMARY_APP_PREFIX + suffix, ""), ACTOR);
        a1 = ((Number) app.get("id")).longValue();
        key = (String) app.get("apiKey");
        u1 = r.user(new Requests.User(USER_NAME, external, "", List.of(d1, d2)), null, ACTOR);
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

    private double count(String kind, String result) {
        return count(metrics, kind, result);
    }

    private double count(MeterRegistry registry, String kind, String result) {
        Counter counter = registry.find(CACHE_LOOKUPS).tags("kind", kind, "result", result).counter();
        return counter == null ? 0 : counter.count();
    }

    @DisplayName("R28 修改全局角色使所有受影响应用进入新缓存代")
    @Test void updatingGlobalRoleInvalidatesBothApplicationGenerations() {
        Map<String, Object> second = r.application(new Requests.Application(SECOND_APP_NAME, SECOND_APP_PREFIX + external, ""), ACTOR);
        long secondApp = ((Number) second.get("id")).longValue();
        String secondKey = (String) second.get("apiKey");
        Long roleId = null;
        try {
            long firstPermission = authorization.savePermission(a1, null, LOGIN_PERMISSION, ACTOR).id();
            long secondPermission = authorization.savePermission(secondApp, null, LOGIN_PERMISSION, ACTOR).id();
            String code = KEY_GENERATION_ROLE_PREFIX + external;
            Set<Long> permissions = Set.of(firstPermission, secondPermission);
            roleId = authorization.saveRole(null, new RoleInput(code, KEY_GENERATION_ROLE_NAME, "", true, Set.of(), permissions), ACTOR).id();

            auth.application(key);
            auth.application(secondKey);
            // 首次读写入密钥索引，第二次读才填充密钥判定缓存。
            auth.application(key);
            auth.application(secondKey);
            double hits = count(APPLICATION_KEY, CACHE_HIT);
            auth.application(key);
            auth.application(secondKey);
            assertThat(count(APPLICATION_KEY, CACHE_HIT) - hits).isGreaterThanOrEqualTo(APP_COUNT);

            authorization.saveRole(roleId, new RoleInput(code, KEY_GENERATION_ROLE_NAME, "", false, Set.of(), permissions), ACTOR);
            double misses = count(APPLICATION_KEY, CACHE_MISS);
            assertThat(auth.application(key).applicationId()).isEqualTo(a1);
            assertThat(auth.application(secondKey).applicationId()).isEqualTo(secondApp);
            assertThat(count(APPLICATION_KEY, CACHE_MISS) - misses).isGreaterThanOrEqualTo(APP_COUNT);
        } finally {
            if (roleId != null) db.update("DELETE FROM global_roles WHERE id=?", roleId);
            db.update("DELETE FROM application_permissions WHERE application_id IN (?,?)", a1, secondApp);
            db.update("DELETE FROM applications WHERE id=?", secondApp);
        }
    }

    @DisplayName("R3/R4/R28 吊销密钥或停用软件后缓存密钥立即失效")
    @Test void revokedOrDisabledApiKeysStopWorkingImmediately() {
        double hits = count(APPLICATION_KEY, CACHE_HIT);
        for (int i = 0; i < KEY_WARMUP_READS; i++) assertThat(auth.application(key).applicationId()).isEqualTo(a1);
        assertThat(count(APPLICATION_KEY, CACHE_HIT) - hits).isGreaterThanOrEqualTo(1);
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
