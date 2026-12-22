package com.melonhub.rbac.requirements.nfr_reliability;

import java.util.Map;

import com.melonhub.rbac.service.structured.cache.StructuredReads;
import com.melonhub.rbac.cache.EpochCacheManager;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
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
abstract class R14_R28_PermissionCacheIntegrationFixture {
    protected static final String ACTOR = "cache-test";
    protected static final String USER_PREFIX = "cache-", USER_NAME = "Cache User";
    protected static final String FIRST_DEPARTMENT_PREFIX = "c1-", SECOND_DEPARTMENT_PREFIX = "c2-";
    protected static final String FIRST_DEPARTMENT_NAME = "Cache One", SECOND_DEPARTMENT_NAME = "Cache Two";
    protected static final String PRIMARY_APP_PREFIX = "ca-", PRIMARY_APP_NAME = "Cache App";
    protected static final String CROSS_INSTANCE_APP_PREFIX = "another-", CROSS_INSTANCE_APP_NAME = "跨实例缓存";
    protected static final String SECOND_APP_PREFIX = "second-", SECOND_APP_NAME = "Second Cache App";
    protected static final String CROSS_APPLICATION_ROLE_PREFIX = "role-", CROSS_APPLICATION_ROLE_NAME = "跨应用缓存角色";
    protected static final String KEY_GENERATION_ROLE_PREFIX = "global-", KEY_GENERATION_ROLE_NAME = "跨应用岗位";
    protected static final String CACHE_LOOKUPS = "melonhub.cache.lookups", APPLICATION_KEY = "apikey", GLOBAL_PERMISSION = "global";
    protected static final String CACHE_HIT = "hit", CACHE_MISS = "miss", CACHE_BYPASS = "bypass";
    protected static final String CACHE_DISABLED = "DISABLED", CACHE_UP = "UP";
    protected static final PermissionInput LOGIN_PERMISSION = new PermissionInput(null, "login", "登录", PermissionKind.LOGIN, null, 0, true);
    protected static final RedisStandaloneConfiguration UNREACHABLE_REDIS = new RedisStandaloneConfiguration("127.0.0.1", 1);
    protected static final Duration COMMAND_TIMEOUT = Duration.ofMillis(200), GRANT_LIFETIME = Duration.ofSeconds(3);
    protected static final Duration EXPIRATION_WAIT = Duration.ofSeconds(6);
    protected static final int APP_COUNT = 2, KEY_WARMUP_READS = 3;
    protected static final AdminPrincipal PLATFORM_OPERATOR = new AdminPrincipal(1L, ACTOR, ACTOR,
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

    protected double count(String kind, String result) {
        return count(metrics, kind, result);
    }

    protected double count(MeterRegistry registry, String kind, String result) {
        Counter counter = registry.find(CACHE_LOOKUPS).tags("kind", kind, "result", result).counter();
        return counter == null ? 0 : counter.count();
    }

    /** 将第二个 Redis 客户端绑定到独立的 Spring Cache 代理，模拟另一实例。 */
    protected StructuredReads reads(PermissionCache backend) {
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
