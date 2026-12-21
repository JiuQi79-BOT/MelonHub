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
import com.melonhub.rbac.service.port.context.ContextUseCase;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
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
    @Autowired ContextUseCase c;
    @Autowired AuthUseCase auth;
    @Autowired AuthorizationUseCase authorization;
    @Autowired GovernanceUseCase g;
    @Autowired WebhookUseCase webhooks;
    @Autowired PermissionCache cache;
    @Autowired MeterRegistry metrics;
    @Autowired JdbcTemplate db;
    @Autowired protected com.melonhub.rbac.security.integrity.RecordProtection domainKeys;
    @Autowired StringRedisTemplate redis;
    @Autowired AuthorizationDao authorizationDao;
    @Autowired IdentityDao identityDao;
    @Autowired RbacDao rbacDao;
    @Autowired ObjectMapper mapper;
    @Autowired PlatformTransactionManager transactions;
    @Value("${melonhub.cache.prefix}") String cachePrefix;
    long d1, d2, a1, u1, r1, r2;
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
        long p1 = r.permission(new Requests.Permission("Read", "item:read", "item", "read"), null, d1, a1, ACTOR);
        long p2 = r.permission(new Requests.Permission("Write", "item:write", "item", "write"), null, d1, a1, ACTOR);
        long pOther = r.permission(new Requests.Permission("Read", "item:read", "item", "read"), null, d2, a1, ACTOR);
        r1 = r.role(new Requests.Role("Reader", "reader", ""), null, d1, a1, ACTOR);
        r2 = r.role(new Requests.Role("Writer", "writer", ""), null, d1, a1, ACTOR);
        long rOther = r.role(new Requests.Role("Reader", "reader", ""), null, d2, a1, ACTOR);
        r.rolePermissions(r1, d1, a1, List.of(p1), ACTOR);
        r.rolePermissions(r2, d1, a1, List.of(p2), ACTOR);
        r.rolePermissions(rOther, d2, a1, List.of(pOther), ACTOR);
        r.userRoles(u1, d1, a1, List.of(r1, r2), ACTOR);
        r.userRoles(u1, d2, a1, List.of(rOther), ACTOR);
    }

    @AfterEach void cleanup() {
        db.update("DELETE FROM users WHERE id=?", u1);
        db.update("DELETE FROM permission_contexts WHERE application_id=?", a1);
        db.update("DELETE FROM roles WHERE application_id=?", a1);
        db.update("DELETE FROM permissions WHERE application_id=?", a1);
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

    private String issue(long dept) { return (String) c.issue(a1, new Requests.Context(external, dept, null), ACTOR).get("contextToken"); }

    private double count(String kind, String result) {
        Counter counter = metrics.find("melonhub.cache.lookups").tags("kind", kind, "result", result).counter();
        return counter == null ? 0 : counter.count();
    }

    @DisplayName("R28 重复校验命中 Redis 缓存且撤权后立即失效")
    @Test void repeatedChecksAreServedFromRedisAndRevocationIsImmediate() {
        String token = issue(d1);
        double hits = count("context", "hit");
        for (int i = 0; i < 3; i++) assertThat(c.check(a1, token, List.of("item:write")).get("allowed")).isEqualTo(true);
        assertThat(count("context", "hit") - hits).isGreaterThanOrEqualTo(2);
        r.rolePermissions(r2, d1, a1, List.of(), ACTOR);
        assertThat(c.check(a1, token, List.of("item:write")).get("allowed")).isEqualTo(false);
        assertThat(c.check(a1, token, List.of("item:read")).get("allowed")).isEqualTo(true);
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

    @DisplayName("R28 部门切换与停用用户不受旧缓存影响立即生效")
    @Test void departmentSwitchAndUserDisableApplyDespiteCachedDecisions() {
        String token = issue(d1);
        c.effective(a1, token);
        c.effective(a1, token);
        String next = issue(d2);
        assertThatThrownBy(() -> c.effective(a1, token)).isInstanceOf(ApiException.class);
        assertThat(c.effective(a1, next).get("permissions")).isEqualTo(List.of("item:read"));
        double hits = count("context", "hit");
        c.effective(a1, next);
        c.effective(a1, next);
        assertThat(count("context", "hit") - hits).isGreaterThanOrEqualTo(1);
        r.userStatus(u1, false, ACTOR);
        assertThatThrownBy(() -> c.effective(a1, next)).isInstanceOf(ApiException.class);
    }

    @DisplayName("R14/R28 角色分配到期时刻缓存即时失效并广播到期事件")
    @Test void lapsedAssignmentEndsCachedDecisionsOnTimeAndIsAnnounced() throws Exception {
        webhooks.create(a1, new Requests.Webhook("expiry", "http://127.0.0.1:1/hook", null, List.of("user.roles.expired"), true), ACTOR);
        db.update("UPDATE user_roles SET expires_at=TIMESTAMPADD(SECOND,3,CURRENT_TIMESTAMP) WHERE user_id=? AND role_id=?", u1, r2);
        com.melonhub.rbac.requirements.support.DomainGrantFixture.sign(db, domainKeys, u1, r2);
        Instant lapse = db.queryForObject("SELECT expires_at FROM user_roles WHERE user_id=? AND role_id=?", Timestamp.class, u1, r2).toInstant();
        String token = issue(d1);
        double hits = count("context", "hit");
        assertThat(c.check(a1, token, List.of("item:write")).get("allowed")).isEqualTo(true);
        assertThat(c.check(a1, token, List.of("item:write")).get("allowed")).isEqualTo(true);
        assertThat(count("context", "hit") - hits).isGreaterThanOrEqualTo(1);
        Thread.sleep(Math.max(0, Duration.between(Instant.now(), lapse).toMillis()) + 300);
        // Nothing was written, yet the cached decision does not outlive the assignment.
        assertThat(c.check(a1, token, List.of("item:write")).get("allowed")).isEqualTo(false);
        assertThat(c.check(a1, token, List.of("item:read")).get("allowed")).isEqualTo(true);
        assertThat(g.expireAssignments(500)).isGreaterThanOrEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_roles WHERE user_id=? AND role_id=?", Long.class, u1, r2)).isZero();
        String payload = db.queryForObject("SELECT d.payload FROM webhook_deliveries d JOIN webhooks w ON w.id=d.webhook_id "
                + "WHERE w.application_id=? AND d.event_type='user.roles.expired'", String.class, a1);
        assertThat(payload).contains(external).contains("\"roleIds\":[" + r2 + "]");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE action='USER_ROLES_EXPIRED' AND target=?", Long.class, external)).isEqualTo(1);
        // A second run finds nothing left to announce.
        g.expireAssignments(500);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE action='USER_ROLES_EXPIRED' AND target=?", Long.class, external)).isEqualTo(1);
    }

    @DisplayName("R14/R28 已到期的起始角色不再贡献继承权限")
    @Test void expiredStartingRoleDoesNotKeepInheritedPermissions() throws Exception {
        r.roleParents(r2, d1, a1, List.of(r1), ACTOR);
        r.userRoles(u1, d1, a1, List.of(r2), ACTOR);
        db.update("UPDATE user_roles SET expires_at=TIMESTAMPADD(SECOND,10,CURRENT_TIMESTAMP) WHERE user_id=? AND role_id=?", u1, r2);
        com.melonhub.rbac.requirements.support.DomainGrantFixture.sign(db, domainKeys, u1, r2);
        Instant lapse = db.queryForObject("SELECT expires_at FROM user_roles WHERE user_id=? AND role_id=?", Timestamp.class, u1, r2).toInstant();
        String token = issue(d1);

        assertThat(c.effective(a1, token).get("permissions")).isEqualTo(List.of("item:read", "item:write"));
        Thread.sleep(Math.max(0, Duration.between(Instant.now(), lapse).toMillis()) + 300);
        assertThat((List<?>) c.effective(a1, token).get("permissions")).isEmpty();
    }

    @DisplayName("R28 批量授角失效旧缓存且新上下文包含新增角色")
    @Test void batchGrantInvalidatesCachedContextAndNewContextIncludesTheRole() {
        r.userRoles(u1, d1, a1, List.of(), ACTOR);
        String token = issue(d1);
        assertThat(c.check(a1, token, List.of("item:write")).get("allowed")).isEqualTo(false);
        c.effective(a1, token);
        r.addUserRoles(d1, a1, new Requests.BatchUserRoles(List.of(u1), List.of(r2), null), ACTOR);
        assertThatThrownBy(() -> c.effective(a1, token)).isInstanceOf(ApiException.class);
        assertThat(c.check(a1, issue(d1), List.of("item:write")).get("allowed")).isEqualTo(true);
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
