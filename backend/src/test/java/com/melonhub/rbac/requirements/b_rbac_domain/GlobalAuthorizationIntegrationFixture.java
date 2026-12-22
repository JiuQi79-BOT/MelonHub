package com.melonhub.rbac.requirements.b_rbac_domain;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
abstract class GlobalAuthorizationIntegrationFixture extends SecurityIntegrationSupport {
    // 路由与请求头
    protected static final String ADMIN = "/api/admin";
    protected static final String AUTHORIZATION = ADMIN + "/authorization";
    protected static final String ADMIN_APPLICATIONS = ADMIN + "/applications";
    protected static final String ADMIN_USERS = ADMIN + "/users";
    protected static final String ADMIN_DEPARTMENTS = ADMIN + "/departments";
    protected static final String BUSINESS_DEPARTMENTS = "/api/v1/departments";
    protected static final String ACCESS_REQUESTS = "/api/v1/global-access-requests";
    protected static final String IDENTITY_LOGIN = "/auth/login";
    protected static final String IDENTITY_ME = "/auth/me";
    protected static final String IDENTITY_LOGOUT = "/auth/logout";
    protected static final String IDENTITY_API_PERMISSIONS = "/auth/api-permissions";
    protected static final String IDENTITY_DEPARTMENTS = "/auth/departments";
    protected static final String IDENTITY_AUDIT = "/auth/audit-logs";
    protected static final String LEGACY_ADMIN_ME = "/api/auth/me";
    protected static final String CONSOLE_AUTH = "/api/auth/console";
    protected static final String CONSOLE_LOGIN = CONSOLE_AUTH + "/login";
    protected static final String CONSOLE_ME = CONSOLE_AUTH + "/me";
    protected static final String CONSOLE_LOGOUT = CONSOLE_AUTH + "/logout";
    protected static final String CONSOLE_PERMISSIONS = CONSOLE_AUTH + "/permissions";
    protected static final String CONSOLE_PASSWORD = CONSOLE_AUTH + "/password";
    protected static final String CONSOLE_MFA_SETUP = CONSOLE_AUTH + "/mfa/setup";
    protected static final String CONSOLE_MFA_CONFIRM = CONSOLE_AUTH + "/mfa/confirm";
    protected static final String CONSOLE_MFA_DISABLE = CONSOLE_AUTH + "/mfa/disable";
    protected static final String AUTHORIZATION_HEADER = "Authorization";
    protected static final String APPLICATION_KEY_HEADER = "X-API-Key";
    protected static final String AUDIENCE_HEADER = "X-MelonHub-Application";
    protected static final String BEARER_PREFIX = "Bearer ";

    protected static final String AUTHORIZED_APPLICATIONS = AUTHORIZATION + "/applications";
    protected static final String ROLES = AUTHORIZATION + "/roles";
    protected static final String CONSTRAINTS = AUTHORIZATION + "/constraints";
    protected static final String CONSTRAINT_STATUS = CONSTRAINTS + "/status";
    protected static final String ROLE_GRANT_IMPORT_SUFFIX = "/role-grants/import";
    protected static final String ROLE_GRANT_IMPORT = AUTHORIZATION + ROLE_GRANT_IMPORT_SUFFIX;
    protected static final String GOVERNANCE = AUTHORIZATION + "/governance";
    protected static final String IDENTITY_PERMISSIONS = "/auth/permissions";
    protected static final String API_CATALOG = "/api-catalog", API_DECISION = "/api-decision", AUDIT_SCOPE = "/audit-scope";
    protected static final String PERMISSION_RESOURCES = "/permissions", STATUS = "/status", SESSIONS = "/sessions";
    protected static final String DECISION = "/decision", REVIEWS = "/reviews";
    protected static final String RATE_LIMIT = "/rate-limit", CONSTRAINT_ENABLED = "/enabled";
    protected static final String CATALOG_PREVIEW = "/preview", CATALOG_IMPORT = "/import";

    // 通用应用、部门、用户与角色样本
    protected static final String EMPTY_TEXT = "";
    protected static final String ACTOR = "test";
    protected static final String EMPLOYEE = "员工";
    protected static final String GLOBAL_USER_PREFIX = "global-user-";
    protected static final String FIRST_APP_PREFIX = "s1-";
    protected static final String SECOND_APP_PREFIX = "s2-";
    protected static final String OTHER_APP_PREFIX = "s3-";
    protected static final String OTHER_APP_NAME = "其他应用";
    protected static final String APP_LOGIN = "login";
    protected static final String ORDERS_PAGE = "orders";
    protected static final String APPROVE_ORDER_BUTTON = "orders:approve";
    protected static final String READ_ORDER_BUTTON = "orders:read";
    protected static final String ORDER_DETAILS_PAGE = "orders:details";
    protected static final String ROLE_NAME = "岗位";
    protected static final String ROLE_CODE_PREFIX = "role-";
    protected static final String TRANSFER_DEPARTMENT_NAME = "调入部门";
    protected static final String TRANSFER_DEPARTMENT_PREFIX = "next-";
    protected static final String TRANSFER_USER_PREFIX = "transfer-";
    protected static final String REMOVABLE_DEPARTMENT_NAME = "待移除";
    protected static final String REMOVABLE_DEPARTMENT_PREFIX = "empty-";
    protected static final String RENAMED_USER_PREFIX = "rename-";
    protected static final String RENAMED_EMPLOYEE_NAME = "课程员工";
    protected static final String UPDATED_EMPLOYEE_NAME = "新姓名";
    protected static final String UPDATED_USERNAME_SUFFIX = "-new";
    protected static final String SHARED_IDENTITY_PREFIX = "shared-identity-";
    protected static final String SHARED_IDENTITY_NAME = "统一身份";

    // 管理作用域与应用生命周期样本
    protected static final String SCOPED_TEST_KEY_NAME = "验证应用密钥";
    protected static final String SCOPED_ROLE_NAME = "尝试越界修改";
    protected static final String SCOPED_ROLE_CODE = "scoped";
    protected static final String MANAGE_CREDENTIALS_PERMISSION = "user.credentials";
    protected static final String DELEGATION_ATTEMPT_PREFIX = "attempt-";
    protected static final String DELEGATED_ADMIN_ROLE_NAME = "控制台管理角色";
    protected static final String CONSOLE_USER_PREFIX = "unified-console-";
    protected static final String CONSOLE_USER_NAME = "统一用户";
    protected static final String CONSOLE_LOGIN_PERMISSION = "console.login";
    protected static final String AUTHORIZATION_VIEW_PERMISSION = "authorization.view";
    protected static final String AUTHORIZATION_CONFIG_PERMISSION = "authorization.configure";
    protected static final String AUTHORIZATION_IMPORT_PERMISSION = "authorization.import";
    protected static final String AUTHORIZATION_ASSIGN_PERMISSION = "authorization.assign";
    protected static final String ROLE_MANAGE_PERMISSION = "role.manage";
    protected static final String ORGANIZATION_VIEW_PERMISSION = "org.view";
    protected static final String USER_STATUS_PERMISSION = "user.status";
    protected static final String USERS_MENU_PERMISSION = "console.users";
    protected static final String DENIED_ROLE_PREFIX = "blocked-";
    protected static final String DENIED_ROLE_NAME = "禁止";
    protected static final String CREATED_ROLE_PREFIX = "created-";
    protected static final String CREATED_ROLE_NAME = "统一身份写入";
    protected static final String DEPARTMENT_ADMIN_NAME = "部门管理员";
    protected static final String SCOPED_CONSOLE_PREFIX = "scoped-console-";
    protected static final String AUTHORIZATION_READER_PREFIX = "reader-";
    protected static final String AUTHORIZATION_READER_NAME = "授权查看";
    protected static final String APPLICATION_ADMIN_USERNAME = "验收软件.admin";
    protected static final String APPLICATION_ADMIN_NAME = "软件管理员";
    protected static final String UPDATED_APP_NAME = "已更新的软件";
    protected static final String CROSS_SCOPE_APP_NAME = "越界的名称";
    protected static final String NEW_APP_NAME = "新增软件";
    protected static final String NEW_APP_PREFIX = "scope-test-";
    protected static final String SECOND_APP_ORIGINAL_NAME = "SecTwo";
    protected static final String PASSWORD_USER_PREFIX = "shared-password-";
    protected static final String PASSWORD_USER_NAME = "统一凭据";
    protected static final String REPLACEMENT_PASSWORD = "New-Test-Only-Passw0rd-2026";
    protected static final String MFA_USER_PREFIX = "shared-mfa-";
    protected static final String MFA_USER_NAME = "统一两步验证";

    // 治理与授权约束样本
    protected static final String GRANT_EVENT_HOOK_NAME = "角色分配变更";
    protected static final String GRANT_EVENT_HOOK_URL = "http://127.0.0.1:1/hook";
    protected static final String GRANT_EVENT = "user.roles.changed";
    protected static final String ACCESS_REQUEST_KEY_NAME = "角色申请调用方";
    protected static final String ACCESS_REQUEST_REASON = "跨应用岗位申请";
    protected static final String ACCESS_REVIEW_REASON = "复核原始授予";
    protected static final String USER_ROLE_SCOPE = "USER_ROLE";
    protected static final String ROLE_PERMISSION_SCOPE = "ROLE_PERMISSION";
    protected static final String CO_OCCURRENCE = "CO_OCCURRENCE";
    protected static final String MUTUAL_EXCLUSION = "MUTUAL_EXCLUSION";
    protected static final String CARDINALITY = "CARDINALITY";
    protected static final String TIME_WINDOW = "TIME_WINDOW";
    protected static final String TIME_WINDOW_CONFLICT = "CONSTRAINT_TIME_WINDOW";
    protected static final String TIME_WINDOW_MESSAGE = "不在允许时间内";
    protected static final String CO_OCCURRENCE_CONFLICT = "CONSTRAINT_CO_OCCURRENCE";
    protected static final String CARDINALITY_CONFLICT = "CONSTRAINT_CARDINALITY";
    protected static final String MUTUAL_EXCLUSION_CONFLICT = "CONSTRAINT_MUTUAL_EXCLUSION";
    protected static final String INTEGRITY_CONFLICT = "INTEGRITY_VIOLATION";

    // 课程应用、目录与审计样本
    protected static final String COURSE_APP_CODE = "course-project-management";
    protected static final String COURSE_APP_NAME = "课程系统";
    protected static final String COURSE_LOGIN_PERMISSION = "course.login";
    protected static final String COURSE_MENU_PERMISSION = "MCO";
    protected static final String CREATE_TERM_AUTHORITY = "TC";
    protected static final String COURSE_DIRECTORY_PERMISSION = "ORG_VIEW";
    protected static final String AUDIT_VIEW_AUTHORITY = "AV";
    protected static final String ORDER_APPROVAL_AUTHORITY = "OA";
    protected static final String COURSE_ADMIN_ROLE_CODE = "course.admin";
    protected static final String COURSE_ADMIN_ROLE_NAME = "课程系统管理员";
    protected static final String COURSE_ADMIN_ROLE_DESCRIPTION = "测试角色";
    protected static final String COURSE_CONTRACT_USER_PREFIX = "course-contract-";
    protected static final String COURSE_CONTRACT_USER_NAME = "课程契约用户";
    protected static final String DIRECTORY_FIXTURE_PREFIX = "global-org-";
    protected static final String DIRECTORY_DEPARTMENT_NAME = "联调组织";
    protected static final String DIRECTORY_USER_NAME = "目录验收";
    protected static final String AUDIT_USER_PREFIX = "global-audit-";
    protected static final String AUDIT_SCOPE_DEPARTMENT_NAME = "授权审计部门";
    protected static final String AUDIT_SCOPE_DEPARTMENT_PREFIX = "audit-scope-";
    protected static final String AUDIT_VIEWER_NAME = "审计验收";
    protected static final String SCORE_CHANGE_EVENT = "score_changed";
    protected static final String OTHER_DEPARTMENT_TARGET = "其他部门";
    protected static final String PLATFORM_ROLE_UPDATE_EVENT = "USER_ROLES_UPDATED";
    protected static final String PLATFORM_AUDIT_TARGET = "普通平台审计";
    protected static final String AUDIT_WRITE_KEY_NAME = "审计写入";
    protected static final String CLASS_OBJECT_TYPE = "class";
    protected static final String AUDITED_CLASS_ID = "cpm-class-42";
    protected static final String OWN_DEPARTMENT_TARGET = "本部门";
    protected static final String AUDIT_NOTE_WITH_SEPARATOR = "text; after=still inside";
    protected static final String RELATED_COURSE_ID = "cpm-course-5";
    protected static final String AUDIT_WRITER_PREFIX = "audit-write-";
    protected static final String AUDIT_WRITER_DEPARTMENT_NAME = "课程写入部门";
    protected static final String AUDIT_WRITER_DEPARTMENT_PREFIX = "audit-write-dept-";
    protected static final String AUDIT_WRITER_NAME = "审计写入教师";
    protected static final String COURSE_AUDIT_KEY_NAME = "课程审计调用";
    protected static final String FOREIGN_AUDIT_KEY_NAME = "其他应用审计调用";
    protected static final String COURSE_OBJECT_TYPE = "course";
    protected static final String AUDITED_COURSE_ID = "cpm-course-42";
    protected static final String AUDITED_COURSE_TARGET = "课程 42";
    protected static final String FOREIGN_AUDIT_EVENT = "OTHER_APPLICATION_EVENT";
    protected static final String FOREIGN_AUDIT_TARGET = "其他应用事件";
    protected static final String ALTERED_AUDIT_TARGET = "课程 42 变更";

    // API 目录及兼容契约
    protected static final OperationInput APPROVE_ORDER = new OperationInput("approve-order", "通过订单", Method.POST, "/orders/{id}/approve", true);
    protected static final OperationInput DISABLED_APPROVAL = new OperationInput(APPROVE_ORDER.code(), "批准订单", Method.POST, APPROVE_ORDER.route(), false);
    protected static final OperationInput SECOND_OPERATION = new OperationInput("other", "另一个 API", Method.GET, "/orders", true);
    protected static final ImportInput CATALOG_UPDATE = new ImportInput(1, List.of(DISABLED_APPROVAL, SECOND_OPERATION));
    protected static final OperationInput ORDER_APPROVAL_BINDING = new OperationInput(
            "approveOrder", "审批", Method.POST, "/orders/{id}", true, ORDER_APPROVAL_AUTHORITY);
    protected static final OperationInput BUILTIN_CATALOG_WRITE = new OperationInput("demo", "示例", Method.GET, "/demo", true);
    protected static final Requests.Application BUILTIN_APP_RENAME = new Requests.Application("平台", "renamed", EMPTY_TEXT);
    protected static final OperationInput CREATE_TERM = new OperationInput("createTerm", "新增学期", Method.POST, "/terms", true, CREATE_TERM_AUTHORITY);
    protected static final OperationInput QUERY_AUDIT = new OperationInput("queryAuditLogs", "查审计", Method.GET, "/audit-logs", true, AUDIT_VIEW_AUTHORITY);
    protected static final OperationInput READ_ORDER = new OperationInput("read-order", "订单", Method.GET, "/orders/{id}", true);
    protected static final OperationInput UPDATED_READ_ORDER = new OperationInput(READ_ORDER.code(), "查看订单", READ_ORDER.method(), READ_ORDER.route(), true);
    protected static final List<String> OBSOLETE_ADMIN_ROUTES = List.of("/roles", "/permissions", "/assignments", "/domains/copy", "/manifest");
    protected static final int BUILTIN_CATALOG_MINIMUM = 60;

    // 状态、边界值与固定请求数据
    protected static final Requests.Enabled DISABLED = new Requests.Enabled(false), ENABLED = new Requests.Enabled(true);
    protected static final Requests.RateLimitUpdate LOWER_POSITIVE_RATE = new Requests.RateLimitUpdate(1);
    protected static final Requests.RateLimitUpdate UNLIMITED_RATE = new Requests.RateLimitUpdate(0);
    protected static final Requests.Webhook ROLE_CHANGE_WEBHOOK = new Requests.Webhook(
            GRANT_EVENT_HOOK_NAME, GRANT_EVENT_HOOK_URL, null, List.of(GRANT_EVENT), true);
    protected static final String PENDING = "PENDING", APPROVE = "APPROVE", APPROVED = "APPROVED";
    protected static final String REVOKE = "REVOKE", REVOKED = "REVOKED", SKIPPED = "SKIPPED";
    protected static final String APPLICATION_SCOPE = "APPLICATION", DEPARTMENT_SCOPE = "DEPARTMENT";
    protected static final int APPLICATION_GRANT_DURATION_DAYS = 30, EXPIRED_SECONDS_AGO = 1, EXPIRATION_BATCH_SIZE = 50;
    protected static final int TOTP_REPLAY_STEP_OFFSET = 2, AUDIT_CHAIN_VERIFICATION_LIMIT = 10_000;
    protected static final int APPLICATION_BLOCKED_MAXIMUM = 0, SINGLE_ASSIGNMENT_MAXIMUM = 1, INHERITANCE_LIMIT = 2;
    protected static final Map<String, Object> EXACTLY_ONE = Map.of("minimum", 1, "maximum", 1);
    protected static final Map<String, Object> REVERSED_BOUNDS = Map.of("minimum", 2, "maximum", 1);
    protected static final long FIRST_ID_ABOVE_INT = 2_147_483_648L, SECOND_ID_ABOVE_INT = 2_147_483_649L;
    protected static final String SUBJECT_QUERY_ID = "1";
    protected static final List<Map<String, Object>> MALFORMED_CARDINALITY = List.of(
            Map.of(), Map.of("minimum", -1), Map.of("maximum", FIRST_ID_ABOVE_INT),
            Map.of("maximum", "4"), Map.of("minimum", 1.25), Map.of("maximum", 2, "kind", "LOCAL"),
            Map.of("maximum", 2, "kind", "DOMAIN"), Map.of("maximum", 2, "departmentId", 1),
            Map.of("maximum", 2, "applicationId", 0), Map.of("maximum", 2, "userId", "3"),
            Map.of("maximum", 2, "roleId", 1.5));
    protected static final List<PermissionPairRule> PERMISSION_PAIR_RULES = List.of(
            new PermissionPairRule(MUTUAL_EXCLUSION, "leftPermissionId", "rightPermissionId"),
            new PermissionPairRule(CO_OCCURRENCE, "requiredPermissionId", "companionPermissionId"));
    protected record PermissionPairRule(String type, String firstKey, String secondKey) {
        List<Map<String, Object>> invalidPairs(long first, long second) {
            return List.of(Map.of(firstKey, first), Map.of(secondKey, second),
                    Map.of(firstKey, first, secondKey, "2"), Map.of(firstKey, -1, secondKey, second), Map.of(firstKey, 1, secondKey, 1));
        }

        Map<String, Object> idsAboveIntRange() {
            return Map.of(firstKey, FIRST_ID_ABOVE_INT, secondKey, SECOND_ID_ABOVE_INT);
        }
    }
    protected static final String CONFLICTING_PERMISSIONS_ROLE = "both";
    protected static final String ABOVE_LIMIT_ROLE_PREFIX = "too-many-", BELOW_LIMIT_ROLE_PREFIX = "too-few-";
    protected static final String ABOVE_LIMIT_ROLE_NAME = "上限", BELOW_LIMIT_ROLE_NAME = "下限";
    protected static final String CONFLICTING_CHILD_CODE = "bad-child", CONFLICTING_CHILD_NAME = "冲突";
    protected static final String EDITED_ISSUER_CODE = "edited", EDITED_ISSUER_NAME = "变更";
    protected static final String PARENT_ROLE_CODE = "parent", ANCESTOR_ROLE_NAME = "查询", DIAMOND_PARENT_NAME = "父角色";
    protected static final String INHERITING_ROLE_CODE = "third", INHERITING_ROLE_NAME = "新增继承";
    protected static final int SCORE_BEFORE = 70, UPDATED_COURSE_SCORE = 80, UPDATED_CLASS_SCORE = 85;
    protected static final Map<String, Object> CLASS_BEFORE = Map.of("note", AUDIT_NOTE_WITH_SEPARATOR, "score", SCORE_BEFORE);
    protected static final Map<String, Object> CLASS_AFTER = Map.of("courseId", RELATED_COURSE_ID, "score", UPDATED_CLASS_SCORE);
    protected static final Map<String, Integer> COURSE_BEFORE = Map.of("score", SCORE_BEFORE), COURSE_AFTER = Map.of("score", UPDATED_COURSE_SCORE);

    @Autowired protected IdentityUseCase identity;
    @Autowired protected com.melonhub.rbac.controller.ConsoleActionCatalog consoleCatalog;
    @Autowired protected WebhookUseCase webhooks;
    protected String operator;
    protected long user;
    protected long loginOne;
    protected long loginTwo;
    protected long pageOne;
    protected long buttonOne;

    @BeforeEach
    void authorizationFixture() throws Exception {
        operator = login(account(AdminPrincipal.SUPER_ADMIN, null));
        user = r.user(new Requests.User(EMPLOYEE, GLOBAL_USER_PREFIX + suffix, EMPTY_TEXT, List.of()), null, ACTOR);
        loginOne = permission(a1, null, APP_LOGIN, PermissionKind.LOGIN);
        loginTwo = permission(a2, null, APP_LOGIN, PermissionKind.LOGIN);
        pageOne = permission(a1, loginOne, ORDERS_PAGE, PermissionKind.PAGE);
        buttonOne = permission(a1, pageOne, APPROVE_ORDER_BUTTON, PermissionKind.BUTTON);
    }

    protected long roleChangeHook(long applicationId) {
        return ((Number) webhooks.create(applicationId, ROLE_CHANGE_WEBHOOK, ACTOR).get("id")).longValue();
    }

    protected void assertUserEvents(long hook, long applicationId, long roleId, String externalId) throws Exception {
        List<String> payloads = db.queryForList("SELECT payload FROM webhook_deliveries WHERE webhook_id=? ORDER BY id", String.class, hook);
        assertThat(payloads).hasSize(3);
        for (String payload : payloads) {
            JsonNode data = mapper.readTree(payload).path("data");
            assertThat(data.path("applicationId").asLong()).isEqualTo(applicationId);
            assertThat(data.path("userId").asLong()).isEqualTo(user);
            assertThat(data.path("externalId").asText()).isEqualTo(externalId);
            assertThat(data.path("roleIds").isArray()).isTrue();
            assertThat(data.path("roleIds").size()).isEqualTo(1);
            assertThat(data.path("roleIds").get(0).asLong()).isEqualTo(roleId);
        }
    }

    protected long responseId(byte[] response) throws Exception {
        return mapper.readTree(response).get("id").asLong();
    }

    protected long consolePermission(String code) {
        return db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code=?
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE, code);
    }

    protected long courseApplication() {
        return ((Number) r.application(new Requests.Application(COURSE_APP_NAME, COURSE_APP_CODE, EMPTY_TEXT), ACTOR)
                .get("id")).longValue();
    }

    protected String courseToken(String username) throws Exception {
        MockHttpServletResponse response = mvc.perform(post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(COURSE_APP_CODE)))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
    }

    protected long permission(long app, Long parent, String code, PermissionKind kind) throws Exception {
        MockHttpServletResponse response = send(post(permissionPath(app)), input(parent, code, kind, true)).andExpect(status().isCreated())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    protected long role(Set<Long> permissions, Set<Long> parents) throws Exception {
        RoleInput body = new RoleInput(ROLE_CODE_PREFIX + java.util.UUID.randomUUID(), ROLE_NAME, EMPTY_TEXT, true, parents, permissions);
        MockHttpServletResponse response = send(post(ROLES), body).andExpect(status().isCreated()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    protected org.springframework.test.web.servlet.ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header(AUTHORIZATION_HEADER, operator);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        return mvc.perform(request);
    }

    protected PermissionInput input(Long parent, String code, PermissionKind kind, boolean enabled) {
        return new PermissionInput(parent, code, code, kind, null, 0, enabled);
    }

    protected String authorizationApplicationPath(long app) { return AUTHORIZED_APPLICATIONS + "/" + app; }
    protected String userApplicationPath(long app) { return AUTHORIZATION + "/users/" + user + "/applications/" + app; }
    protected String consoleScopePath(long id) { return AUTHORIZATION + "/console-operators/" + id + "/scope"; }
    protected String catalogPath(long app) { return authorizationApplicationPath(app) + API_CATALOG; }
    protected String grantsPath() { return AUTHORIZATION + "/users/" + user + "/roles"; }
    protected String permissionPath(long app) { return authorizationApplicationPath(app) + PERMISSION_RESOURCES; }
    protected String grantPath(long role) { return grantsPath() + "/" + role; }
    protected String effectivePath(long app) { return userApplicationPath(app) + PERMISSION_RESOURCES; }

    @Autowired protected jakarta.persistence.EntityManager persistence;

    protected long constraint(String scope, String type, Map<String, Object> params) throws Exception {
        byte[] body = send(post(CONSTRAINTS), Map.of("scope", scope, "type", type,
                "enabled", true, "params", params)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray();
        return mapper.readTree(body).get("id").asLong();
    }

    @org.springframework.boot.test.context.TestConfiguration
    static class Extension {
        @org.springframework.context.annotation.Bean
        ConstraintChecker timeWindow() {
            return new ConstraintChecker() {
                public boolean supports(ConstraintType type) { return type.value().equals(TIME_WINDOW); }
                public java.util.Optional<ConstraintViolation> validate(ConstraintDefinition d, ConstraintContext context) {
                    return java.util.Optional.of(new ConstraintViolation(d.id(), TIME_WINDOW_CONFLICT, TIME_WINDOW_MESSAGE));
                }
            };
        }
    }

    @Autowired protected com.melonhub.rbac.service.port.audit.AuditSealUseCase sealer;

    @Autowired protected com.melonhub.rbac.service.port.governance.GovernanceUseCase governance;

}
