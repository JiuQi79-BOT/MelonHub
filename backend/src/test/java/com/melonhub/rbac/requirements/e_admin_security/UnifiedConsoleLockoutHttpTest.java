package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.Totp;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.AdminFunction;
import java.util.EnumSet;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** R16 统一控制台账号锁定和 R17 并发口令消费。每次 HTTP 调用使用独立的业务事务。 */
@SpringBootTest(properties = "melonhub.identity.unified-console-enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class UnifiedConsoleLockoutHttpTest {
    // 仅作为造数、回收夹具时的服务调用者。HTTP 登录只能使用下方统一用户。
    private static final AdminPrincipal FIXTURE_OWNER = new AdminPrincipal(Long.MAX_VALUE, "test-owner", "测试操作员",
            AdminPrincipal.SUPER_ADMIN, "测试操作员", EnumSet.allOf(AdminFunction.class),
            true, AdminPrincipal.MANAGER, true, Set.of(), true, Set.of());
    private static final String PROFILE = "/api/auth/console/me", LOGOUT = "/api/auth/console/logout";
    private static final String AUTHORIZATION = "Authorization";
    private static final int NO_CONTENT = 204;
    private static final String CONSOLE_LOGIN = "/api/auth/console/login", SETUP = "/api/auth/console/mfa/setup";
    private static final String CONFIRM = "/api/auth/console/mfa/confirm", COURSE_LOGIN = "/auth/login";
    private static final String COURSE = "course-project-management", COURSE_NAME = "账号锁定课程测试";
    private static final String LOGIN_PERMISSION = "console.login", COURSE_PERMISSION = "course.login";
    private static final String ACTOR_PREFIX = "console-lock-", OTHER_SUFFIX = "-other", USER_NAME = "账号锁定测试用户";
    private static final String PASSWORD = "Lockout-Test-Passw0rd", WRONG = "Wrong-Lockout-Test-Passw0rd";
    private static final String UNAUTHORIZED_CODE = "UNAUTHORIZED", LOCKED_CODE = "ACCOUNT_LOCKED";
    private static final String MFA_REQUIRED = "MFA_REQUIRED", MFA_INVALID = "MFA_INVALID";
    private static final int MAX_FAILURES = 5, LOCK_SECONDS = 15 * 60, TIMING_TOLERANCE_SECONDS = 10;
    private static final int OK = 200, UNAUTHORIZED = 401, FORBIDDEN = 403;
    private static final int DISTINCT_TOTP_CANDIDATES = 4, SUFFIX_LENGTH = 12;
    private static final String ROLE_REMOVAL_EVENT = "GLOBAL_ROLE_DELETED";
    private static final int RACING_REQUESTS = 2, RACE_TIMEOUT_SECONDS = 15;
    private static final String RETAIN_PRIOR_TOTP_STEP = "UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?";
    private static final String ACTIVE_CONSOLE_SESSIONS = """
            SELECT COUNT(*) FROM identity_sessions WHERE user_id=? AND audience=? AND revoked_at IS NULL
            """;
    private static final String COUNTER = "SELECT console_failed_attempts FROM identity_credentials WHERE user_id=?";
    private static final String LOCK_EXPIRY = "SELECT console_locked_until FROM identity_credentials WHERE user_id=?";
    private static final String LOCK_REMAINING = """
            SELECT TIMESTAMPDIFF(SECOND, CURRENT_TIMESTAMP, console_locked_until)
            FROM identity_credentials WHERE user_id=?
            """;
    private static final String EXPIRE_LOCK = """
            UPDATE identity_credentials SET console_locked_until=TIMESTAMPADD(SECOND,-1,CURRENT_TIMESTAMP) WHERE user_id=?
            """;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate db;
    @Autowired private IdentityUseCase identity;
    @Autowired private AuthorizationUseCase authorization;
    @Autowired private RbacUseCase rbac;

    private String target;
    private String other;
    private long targetId;
    private long otherId;
    private long roleId;
    private long course;
    private long coursePermission;

    @BeforeEach
    void committedConsoleFixture() {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        target = ACTOR_PREFIX + Credentials.token().substring(0, SUFFIX_LENGTH);
        other = target + OTHER_SUFFIX;
        targetId = provision(target);
        otherId = provision(other);
        long consolePermission = db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code=?
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE, LOGIN_PERMISSION);
        course = ((Number) rbac.application(new Requests.Application(COURSE_NAME, COURSE, ""), target).get("id")).longValue();
        coursePermission = authorization.savePermission(course, null,
                new PermissionInput(null, COURSE_PERMISSION, COURSE_PERMISSION, PermissionKind.LOGIN, null, 0, true), target).id();
        roleId = authorization.saveRole(null, new RoleInput(target, USER_NAME, "", true, Set.of(),
                Set.of(consolePermission, coursePermission)), target, FIXTURE_OWNER).id();
        authorization.grant(targetId, roleId, new GrantInput(null), target);
        authorization.grant(otherId, roleId, new GrantInput(null), target);
    }

    @AfterEach
    void removeCommittedFixture() {
        if (otherId != 0) rbac.deleteUser(otherId, target, null);
        if (targetId != 0) rbac.deleteUser(targetId, target, null);
        if (roleId != 0) authorization.deleteRole(roleId, FIXTURE_OWNER);
        if (coursePermission != 0) authorization.deletePermission(course, coursePermission, target);
        if (course != 0) rbac.deleteApplication(course, target);
        if (target != null) {
            db.update("""
                    DELETE FROM audit_events WHERE seal_seq IS NULL
                    AND (actor IN (?,?) OR (action=? AND target=?))
                    """, target, other, ROLE_REMOVAL_EVENT, target);
        }
    }

    @Test
    void currentConsoleOnlySignsInReadsProfileAndEndsTheSameSession() throws Exception {
        JsonNode session = signIn(target, PASSWORD, null, OK);
        assertThat(session.required("userId").longValue()).isEqualTo(targetId);
        String token = "Bearer " + session.required("accessToken").asText();
        JsonNode profile = call(get(PROFILE).header(AUTHORIZATION, token), null, OK);
        assertThat(profile.required("id").longValue()).isEqualTo(targetId);
        assertThat(profile.required("username").asText()).isEqualTo(target);
        call(post(LOGOUT).header(AUTHORIZATION, token), null, NO_CONTENT);
        call(get(PROFILE).header(AUTHORIZATION, token), null, UNAUTHORIZED);
        call(post(LOGOUT).header(AUTHORIZATION, token), null, UNAUTHORIZED);
    }

    @Test
    void consoleLockoutCommitsAtThresholdAndRecoversWithoutLockingCourseOrOtherUser() throws Exception {
        repeatWrongPasswordUntilBeforeThreshold();
        assertThat(lockExpiry()).isNull();
        assertThat(failures()).isEqualTo(MAX_FAILURES - 1);
        signIn(target, PASSWORD, null, OK);
        assertThat(failures()).isZero();

        repeatWrongPasswordUntilBeforeThreshold();
        assertCode(signIn(target, WRONG, null, FORBIDDEN), LOCKED_CODE);
        Timestamp lockedUntil = lockExpiry();
        assertThat(lockedUntil).isNotNull();
        assertThat(db.queryForObject(LOCK_REMAINING, Integer.class, targetId))
                .isBetween(LOCK_SECONDS - TIMING_TOLERANCE_SECONDS, LOCK_SECONDS);
        assertCode(signIn(target, PASSWORD, null, FORBIDDEN), LOCKED_CODE);
        assertCode(signIn(target, WRONG, null, FORBIDDEN), LOCKED_CODE);
        assertThat(lockExpiry()).isEqualTo(lockedUntil);

        assertThat(signIn(other, PASSWORD, null, OK).required("userId").asLong()).isEqualTo(otherId);
        JsonNode courseSession = call(post(COURSE_LOGIN), new Requests.IdentityLogin(target, PASSWORD, List.of(COURSE)), OK);
        assertThat(courseSession.required("accessToken").asText()).isNotBlank();
        assertThat(lockExpiry()).isEqualTo(lockedUntil);
        assertCode(signIn(target, PASSWORD, null, FORBIDDEN), LOCKED_CODE);

        assertThat(db.update(EXPIRE_LOCK, targetId)).isOne();
        assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
        assertThat(failures()).isOne();
        assertThat(lockExpiry()).isNull();
        assertThat(signIn(target, PASSWORD, null, OK).required("userId").asLong()).isEqualTo(targetId);
        assertThat(failures()).isZero();
    }

    @Test
    void absentTotpDoesNotCountButWrongTotpSharesThePasswordFailureThreshold() throws Exception {
        String secret = enrollMfa();
        String badCode = java.util.stream.IntStream.range(0, DISTINCT_TOTP_CANDIDATES)
                .mapToObj(number -> "%06d".formatted(number))
                .filter(code -> Totp.verify(secret, code) == null).findFirst().orElseThrow();

        assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
        for (int count = 1; count < MAX_FAILURES - 1; count++) {
            assertCode(signIn(target, PASSWORD, badCode, UNAUTHORIZED), MFA_INVALID);
        }
        assertThat(failures()).isEqualTo(MAX_FAILURES - 1);
        for (int count = 0; count < MAX_FAILURES; count++) {
            assertCode(signIn(target, PASSWORD, null, UNAUTHORIZED), MFA_REQUIRED);
        }
        assertThat(failures()).isEqualTo(MAX_FAILURES - 1);
        assertThat(lockExpiry()).isNull();

        assertCode(signIn(target, PASSWORD, badCode, FORBIDDEN), LOCKED_CODE);
        assertThat(lockExpiry()).isNotNull();
        assertCode(signIn(target, PASSWORD, null, FORBIDDEN), LOCKED_CODE);
    }

    @Test
    void concurrentUnifiedConsoleLoginsCanConsumeTheSameTotpCodeOnlyOnce() throws Exception {
        String secret = enrollMfa();
        long step = Totp.currentStep();
        db.update(RETAIN_PRIOR_TOTP_STEP, step - 1, targetId);
        String code = Totp.codeAt(secret, step);
        CountDownLatch ready = new CountDownLatch(RACING_REQUESTS);
        CountDownLatch release = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(RACING_REQUESTS);
        java.util.concurrent.Callable<MvcResult> signIn = () -> {
            ready.countDown();
            assertThat(release.await(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            return perform(post(CONSOLE_LOGIN), loginBody(target, PASSWORD, code));
        };
        try {
            var first = workers.submit(signIn);
            var second = workers.submit(signIn);
            assertThat(ready.await(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            release.countDown();
            var responses = List.of(first.get(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS),
                    second.get(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertThat(responses).extracting(result -> result.getResponse().getStatus())
                    .containsExactlyInAnyOrder(OK, UNAUTHORIZED);
            for (var result : responses) {
                var response = result.getResponse();
                JsonNode json = mapper.readTree(response.getContentAsByteArray());
                if (response.getStatus() == OK) assertThat(json.required("userId").asLong()).isEqualTo(targetId);
                else assertCode(json, MFA_INVALID);
            }
            assertThat(db.queryForObject(ACTIVE_CONSOLE_SESSIONS, Long.class, targetId,
                    ConsoleIdentityUseCase.APPLICATION_CODE)).isOne();
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }

    private String enrollMfa() throws Exception {
        String token = "Bearer " + signIn(target, PASSWORD, null, OK).required("accessToken").asText();
        String secret = call(post(SETUP).header("Authorization", token), null, OK).required("secret").asText();
        String currentCode = Totp.codeAt(secret, Totp.currentStep());
        call(post(CONFIRM).header("Authorization", token), new Requests.MfaCode(currentCode), OK);
        return secret;
    }

    private long provision(String username) {
        return identity.provisionUser(new Requests.User(USER_NAME, username, "", List.of()), PASSWORD, target);
    }

    private void repeatWrongPasswordUntilBeforeThreshold() throws Exception {
        for (int count = 1; count < MAX_FAILURES; count++) {
            assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
            assertThat(failures()).isEqualTo(count);
        }
    }

    private int failures() {
        return db.queryForObject(COUNTER, Integer.class, targetId);
    }

    private Timestamp lockExpiry() {
        return db.queryForObject(LOCK_EXPIRY, Timestamp.class, targetId);
    }

    private JsonNode signIn(String username, String password, String code, int expected) throws Exception {
        return call(post(CONSOLE_LOGIN), loginBody(username, password, code), expected);
    }

    private Map<String, String> loginBody(String username, String password, String code) {
        var body = new HashMap<>(Map.of("username", username, "password", password));
        if (code != null) body.put("mfaCode", code);
        return body;
    }

    private void assertCode(JsonNode response, String code) {
        assertThat(response.required("code").asText()).isEqualTo(code);
    }

    private JsonNode call(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        var exchange = perform(request, body);
        var response = exchange.getResponse();
        JsonNode result = mapper.readTree(response.getContentAsByteArray());
        assertThat(response.getStatus()).as("%s %s", exchange.getRequest().getRequestURI(), result.path("code").asText())
                .isEqualTo(expected);
        return result;
    }

    private MvcResult perform(MockHttpServletRequestBuilder request, Object body) throws Exception {
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        return mvc.perform(request).andReturn();
    }
}
