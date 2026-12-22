package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.Totp;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.sql.Timestamp;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
abstract class UnifiedConsoleLockoutHttpFixture {
    // 仅作为造数、回收夹具时的服务调用者。HTTP 登录只能使用下方统一用户。
    protected static final AdminPrincipal FIXTURE_OWNER = new AdminPrincipal(Long.MAX_VALUE, "test-owner", "测试操作员",
            AdminPrincipal.SUPER_ADMIN, "测试操作员", EnumSet.allOf(AdminFunction.class),
            true, AdminPrincipal.MANAGER, true, Set.of(), true, Set.of());
    protected static final String PROFILE = "/api/auth/console/me", LOGOUT = "/api/auth/console/logout";
    protected static final String AUTHORIZATION = "Authorization", BEARER = "Bearer ";
    protected static final String MISSING_SUFFIX = "-missing", ROLES = "/api/admin/authorization/roles";
    protected static final int NO_CONTENT = 204;
    protected static final String CONSOLE_LOGIN = "/api/auth/console/login", SETUP = "/api/auth/console/mfa/setup";
    protected static final String CONFIRM = "/api/auth/console/mfa/confirm", COURSE_LOGIN = "/auth/login";
    protected static final String COURSE = "course-project-management", COURSE_NAME = "账号锁定课程测试";
    protected static final String LOGIN_PERMISSION = "console.login", COURSE_PERMISSION = "course.login";
    protected static final String ACTOR_PREFIX = "console-lock-", OTHER_SUFFIX = "-other", USER_NAME = "账号锁定测试用户";
    protected static final String PASSWORD = "Lockout-Test-Passw0rd", WRONG = "Wrong-Lockout-Test-Passw0rd";
    protected static final String UNAUTHORIZED_CODE = "UNAUTHORIZED", LOCKED_CODE = "ACCOUNT_LOCKED";
    protected static final String MFA_REQUIRED = "MFA_REQUIRED", MFA_INVALID = "MFA_INVALID";
    protected static final int MAX_FAILURES = 5, LOCK_SECONDS = 15 * 60, TIMING_TOLERANCE_SECONDS = 10;
    protected static final int OK = 200, UNAUTHORIZED = 401, FORBIDDEN = 403;
    protected static final int DISTINCT_TOTP_CANDIDATES = 4, SUFFIX_LENGTH = 12;
    protected static final String ROLE_REMOVAL_EVENT = "GLOBAL_ROLE_DELETED";
    protected static final int RACING_REQUESTS = 2, RACE_TIMEOUT_SECONDS = 15;
    protected static final String RETAIN_PRIOR_TOTP_STEP = "UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?";
    protected static final String ACTIVE_CONSOLE_SESSIONS = """
            SELECT COUNT(*) FROM identity_sessions WHERE user_id=? AND audience=? AND revoked_at IS NULL
            """;
    protected static final String COUNTER = "SELECT console_failed_attempts FROM identity_credentials WHERE user_id=?";
    protected static final String LOCK_EXPIRY = "SELECT console_locked_until FROM identity_credentials WHERE user_id=?";
    protected static final String LOCK_REMAINING = """
            SELECT TIMESTAMPDIFF(SECOND, CURRENT_TIMESTAMP, console_locked_until)
            FROM identity_credentials WHERE user_id=?
            """;
    protected static final String EXPIRE_LOCK = """
            UPDATE identity_credentials SET console_locked_until=TIMESTAMPADD(SECOND,-1,CURRENT_TIMESTAMP) WHERE user_id=?
            """;

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper mapper;
    @Autowired protected JdbcTemplate db;
    @Autowired protected IdentityUseCase identity;
    @Autowired protected AuthorizationUseCase authorization;
    @Autowired protected RbacUseCase rbac;

    protected String target;
    protected String other;
    protected long targetId;
    protected long otherId;
    protected long roleId;
    protected long course;
    protected long coursePermission;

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

    protected String enrollMfa() throws Exception {
        String token = BEARER + signIn(target, PASSWORD, null, OK).required("accessToken").asText();
        String secret = call(post(SETUP).header(AUTHORIZATION, token), null, OK).required("secret").asText();
        String currentCode = Totp.codeAt(secret, Totp.currentStep());
        call(post(CONFIRM).header(AUTHORIZATION, token), new Requests.MfaCode(currentCode), OK);
        return secret;
    }

    protected long provision(String username) {
        return identity.provisionUser(new Requests.User(USER_NAME, username, "", List.of()), PASSWORD, target);
    }

    protected void repeatWrongPasswordUntilBeforeThreshold() throws Exception {
        for (int count = 1; count < MAX_FAILURES; count++) {
            assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
            assertThat(failures()).isEqualTo(count);
        }
    }

    protected int failures() {
        return db.queryForObject(COUNTER, Integer.class, targetId);
    }

    protected Timestamp lockExpiry() {
        return db.queryForObject(LOCK_EXPIRY, Timestamp.class, targetId);
    }

    protected JsonNode signIn(String username, String password, String code, int expected) throws Exception {
        return call(post(CONSOLE_LOGIN), loginBody(username, password, code), expected);
    }

    protected Map<String, String> loginBody(String username, String password, String code) {
        var body = new HashMap<>(Map.of("username", username, "password", password));
        if (code != null) body.put("mfaCode", code);
        return body;
    }

    protected void assertCode(JsonNode response, String code) {
        assertThat(response.required("code").asText()).isEqualTo(code);
    }

    protected JsonNode call(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        var exchange = perform(request, body);
        var response = exchange.getResponse();
        JsonNode result = mapper.readTree(response.getContentAsByteArray());
        assertThat(response.getStatus()).as("%s %s", exchange.getRequest().getRequestURI(), result.path("code").asText())
                .isEqualTo(expected);
        return result;
    }

    protected MvcResult perform(MockHttpServletRequestBuilder request, Object body) throws Exception {
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        return mvc.perform(request).andReturn();
    }
}
