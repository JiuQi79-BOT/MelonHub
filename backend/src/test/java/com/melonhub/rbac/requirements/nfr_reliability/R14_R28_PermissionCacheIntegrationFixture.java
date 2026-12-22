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
abstract class R14_R28_PermissionCacheIntegrationFixture {
    static final String ACTOR = "cache-test";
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

    double count(String kind, String result) {
        Counter counter = metrics.find("melonhub.cache.lookups").tags("kind", kind, "result", result).counter();
        return counter == null ? 0 : counter.count();
    }

    /** 将第二个 Redis 客户端绑定到独立的 Spring Cache 代理，模拟另一实例。 */
    StructuredReads reads(PermissionCache backend) {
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
