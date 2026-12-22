package com.melonhub.rbac.requirements.b_rbac_domain;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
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

@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationTest.Extension.class)
class GlobalAuthorizationIntegrationTest extends SecurityIntegrationSupport {
    // 路由与请求头
    private static final String ADMIN = "/api/admin";
    private static final String AUTHORIZATION = ADMIN + "/authorization";
    private static final String ADMIN_APPLICATIONS = ADMIN + "/applications";
    private static final String ADMIN_USERS = ADMIN + "/users";
    private static final String ADMIN_DEPARTMENTS = ADMIN + "/departments";
    private static final String BUSINESS_DEPARTMENTS = "/api/v1/departments";
    private static final String ACCESS_REQUESTS = "/api/v1/global-access-requests";
    private static final String IDENTITY_LOGIN = "/auth/login";
    private static final String IDENTITY_ME = "/auth/me";
    private static final String IDENTITY_LOGOUT = "/auth/logout";
    private static final String IDENTITY_API_PERMISSIONS = "/auth/api-permissions";
    private static final String IDENTITY_DEPARTMENTS = "/auth/departments";
    private static final String IDENTITY_AUDIT = "/auth/audit-logs";
    private static final String LEGACY_ADMIN_ME = "/api/auth/me";
    private static final String CONSOLE_AUTH = "/api/auth/console";
    private static final String CONSOLE_LOGIN = CONSOLE_AUTH + "/login";
    private static final String CONSOLE_ME = CONSOLE_AUTH + "/me";
    private static final String CONSOLE_LOGOUT = CONSOLE_AUTH + "/logout";
    private static final String CONSOLE_PERMISSIONS = CONSOLE_AUTH + "/permissions";
    private static final String CONSOLE_PASSWORD = CONSOLE_AUTH + "/password";
    private static final String CONSOLE_MFA_SETUP = CONSOLE_AUTH + "/mfa/setup";
    private static final String CONSOLE_MFA_CONFIRM = CONSOLE_AUTH + "/mfa/confirm";
    private static final String CONSOLE_MFA_DISABLE = CONSOLE_AUTH + "/mfa/disable";
    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String APPLICATION_KEY_HEADER = "X-API-Key";
    private static final String AUDIENCE_HEADER = "X-MelonHub-Application";
    private static final String BEARER_PREFIX = "Bearer ";

    private static final String AUTHORIZED_APPLICATIONS = AUTHORIZATION + "/applications";
    private static final String ROLES = AUTHORIZATION + "/roles";
    private static final String CONSTRAINTS = AUTHORIZATION + "/constraints";
    private static final String CONSTRAINT_STATUS = CONSTRAINTS + "/status";
    private static final String ROLE_GRANT_IMPORT_SUFFIX = "/role-grants/import";
    private static final String ROLE_GRANT_IMPORT = AUTHORIZATION + ROLE_GRANT_IMPORT_SUFFIX;
    private static final String GOVERNANCE = AUTHORIZATION + "/governance";
    private static final String IDENTITY_PERMISSIONS = "/auth/permissions";
    private static final String API_CATALOG = "/api-catalog", API_DECISION = "/api-decision", AUDIT_SCOPE = "/audit-scope";
    private static final String PERMISSION_RESOURCES = "/permissions", STATUS = "/status", SESSIONS = "/sessions";
    private static final String DECISION = "/decision", REVIEWS = "/reviews";
    private static final String RATE_LIMIT = "/rate-limit", CONSTRAINT_ENABLED = "/enabled";
    private static final String CATALOG_PREVIEW = "/preview", CATALOG_IMPORT = "/import";

    // 通用应用、部门、用户与角色样本
    private static final String EMPTY_TEXT = "";
    private static final String ACTOR = "test";
    private static final String EMPLOYEE = "员工";
    private static final String GLOBAL_USER_PREFIX = "global-user-";
    private static final String FIRST_APP_PREFIX = "s1-";
    private static final String SECOND_APP_PREFIX = "s2-";
    private static final String OTHER_APP_PREFIX = "s3-";
    private static final String OTHER_APP_NAME = "其他应用";
    private static final String APP_LOGIN = "login";
    private static final String ORDERS_PAGE = "orders";
    private static final String APPROVE_ORDER_BUTTON = "orders:approve";
    private static final String READ_ORDER_BUTTON = "orders:read";
    private static final String ORDER_DETAILS_PAGE = "orders:details";
    private static final String ROLE_NAME = "岗位";
    private static final String ROLE_CODE_PREFIX = "role-";
    private static final String TRANSFER_DEPARTMENT_NAME = "调入部门";
    private static final String TRANSFER_DEPARTMENT_PREFIX = "next-";
    private static final String TRANSFER_USER_PREFIX = "transfer-";
    private static final String REMOVABLE_DEPARTMENT_NAME = "待移除";
    private static final String REMOVABLE_DEPARTMENT_PREFIX = "empty-";
    private static final String RENAMED_USER_PREFIX = "rename-";
    private static final String RENAMED_EMPLOYEE_NAME = "课程员工";
    private static final String UPDATED_EMPLOYEE_NAME = "新姓名";
    private static final String UPDATED_USERNAME_SUFFIX = "-new";
    private static final String SHARED_IDENTITY_PREFIX = "shared-identity-";
    private static final String SHARED_IDENTITY_NAME = "统一身份";

    // 管理作用域与应用生命周期样本
    private static final String SCOPED_TEST_KEY_NAME = "验证应用密钥";
    private static final String SCOPED_ROLE_NAME = "尝试越界修改";
    private static final String SCOPED_ROLE_CODE = "scoped";
    private static final String MANAGE_CREDENTIALS_PERMISSION = "user.credentials";
    private static final String DELEGATION_ATTEMPT_PREFIX = "attempt-";
    private static final String DELEGATED_ADMIN_ROLE_NAME = "控制台管理角色";
    private static final String CONSOLE_USER_PREFIX = "unified-console-";
    private static final String CONSOLE_USER_NAME = "统一用户";
    private static final String CONSOLE_LOGIN_PERMISSION = "console.login";
    private static final String AUTHORIZATION_VIEW_PERMISSION = "authorization.view";
    private static final String AUTHORIZATION_CONFIG_PERMISSION = "authorization.configure";
    private static final String AUTHORIZATION_IMPORT_PERMISSION = "authorization.import";
    private static final String AUTHORIZATION_ASSIGN_PERMISSION = "authorization.assign";
    private static final String ROLE_MANAGE_PERMISSION = "role.manage";
    private static final String ORGANIZATION_VIEW_PERMISSION = "org.view";
    private static final String USER_STATUS_PERMISSION = "user.status";
    private static final String USERS_MENU_PERMISSION = "console.users";
    private static final String DENIED_ROLE_PREFIX = "blocked-";
    private static final String DENIED_ROLE_NAME = "禁止";
    private static final String CREATED_ROLE_PREFIX = "created-";
    private static final String CREATED_ROLE_NAME = "统一身份写入";
    private static final String DEPARTMENT_ADMIN_NAME = "部门管理员";
    private static final String SCOPED_CONSOLE_PREFIX = "scoped-console-";
    private static final String AUTHORIZATION_READER_PREFIX = "reader-";
    private static final String AUTHORIZATION_READER_NAME = "授权查看";
    private static final String APPLICATION_ADMIN_USERNAME = "验收软件.admin";
    private static final String APPLICATION_ADMIN_NAME = "软件管理员";
    private static final String UPDATED_APP_NAME = "已更新的软件";
    private static final String CROSS_SCOPE_APP_NAME = "越界的名称";
    private static final String NEW_APP_NAME = "新增软件";
    private static final String NEW_APP_PREFIX = "scope-test-";
    private static final String SECOND_APP_ORIGINAL_NAME = "SecTwo";
    private static final String PASSWORD_USER_PREFIX = "shared-password-";
    private static final String PASSWORD_USER_NAME = "统一凭据";
    private static final String REPLACEMENT_PASSWORD = "New-Test-Only-Passw0rd-2026";
    private static final String MFA_USER_PREFIX = "shared-mfa-";
    private static final String MFA_USER_NAME = "统一两步验证";

    // 治理与授权约束样本
    private static final String GRANT_EVENT_HOOK_NAME = "角色分配变更";
    private static final String GRANT_EVENT_HOOK_URL = "http://127.0.0.1:1/hook";
    private static final String GRANT_EVENT = "user.roles.changed";
    private static final String ACCESS_REQUEST_KEY_NAME = "角色申请调用方";
    private static final String ACCESS_REQUEST_REASON = "跨应用岗位申请";
    private static final String ACCESS_REVIEW_REASON = "复核原始授予";
    private static final String USER_ROLE_SCOPE = "USER_ROLE";
    private static final String ROLE_PERMISSION_SCOPE = "ROLE_PERMISSION";
    private static final String CO_OCCURRENCE = "CO_OCCURRENCE";
    private static final String MUTUAL_EXCLUSION = "MUTUAL_EXCLUSION";
    private static final String CARDINALITY = "CARDINALITY";
    private static final String TIME_WINDOW = "TIME_WINDOW";
    private static final String TIME_WINDOW_CONFLICT = "CONSTRAINT_TIME_WINDOW";
    private static final String TIME_WINDOW_MESSAGE = "不在允许时间内";
    private static final String CO_OCCURRENCE_CONFLICT = "CONSTRAINT_CO_OCCURRENCE";
    private static final String CARDINALITY_CONFLICT = "CONSTRAINT_CARDINALITY";
    private static final String MUTUAL_EXCLUSION_CONFLICT = "CONSTRAINT_MUTUAL_EXCLUSION";
    private static final String INTEGRITY_CONFLICT = "INTEGRITY_VIOLATION";

    // 课程应用、目录与审计样本
    private static final String COURSE_APP_CODE = "course-project-management";
    private static final String COURSE_APP_NAME = "课程系统";
    private static final String COURSE_LOGIN_PERMISSION = "course.login";
    private static final String COURSE_MENU_PERMISSION = "MCO";
    private static final String CREATE_TERM_AUTHORITY = "TC";
    private static final String COURSE_DIRECTORY_PERMISSION = "ORG_VIEW";
    private static final String AUDIT_VIEW_AUTHORITY = "AV";
    private static final String ORDER_APPROVAL_AUTHORITY = "OA";
    private static final String COURSE_ADMIN_ROLE_CODE = "course.admin";
    private static final String COURSE_ADMIN_ROLE_NAME = "课程系统管理员";
    private static final String COURSE_ADMIN_ROLE_DESCRIPTION = "测试角色";
    private static final String COURSE_CONTRACT_USER_PREFIX = "course-contract-";
    private static final String COURSE_CONTRACT_USER_NAME = "课程契约用户";
    private static final String DIRECTORY_FIXTURE_PREFIX = "global-org-";
    private static final String DIRECTORY_DEPARTMENT_NAME = "联调组织";
    private static final String DIRECTORY_USER_NAME = "目录验收";
    private static final String AUDIT_USER_PREFIX = "global-audit-";
    private static final String AUDIT_SCOPE_DEPARTMENT_NAME = "授权审计部门";
    private static final String AUDIT_SCOPE_DEPARTMENT_PREFIX = "audit-scope-";
    private static final String AUDIT_VIEWER_NAME = "审计验收";
    private static final String SCORE_CHANGE_EVENT = "score_changed";
    private static final String OTHER_DEPARTMENT_TARGET = "其他部门";
    private static final String PLATFORM_ROLE_UPDATE_EVENT = "USER_ROLES_UPDATED";
    private static final String PLATFORM_AUDIT_TARGET = "普通平台审计";
    private static final String AUDIT_WRITE_KEY_NAME = "审计写入";
    private static final String CLASS_OBJECT_TYPE = "class";
    private static final String AUDITED_CLASS_ID = "cpm-class-42";
    private static final String OWN_DEPARTMENT_TARGET = "本部门";
    private static final String AUDIT_NOTE_WITH_SEPARATOR = "text; after=still inside";
    private static final String RELATED_COURSE_ID = "cpm-course-5";
    private static final String AUDIT_WRITER_PREFIX = "audit-write-";
    private static final String AUDIT_WRITER_DEPARTMENT_NAME = "课程写入部门";
    private static final String AUDIT_WRITER_DEPARTMENT_PREFIX = "audit-write-dept-";
    private static final String AUDIT_WRITER_NAME = "审计写入教师";
    private static final String COURSE_AUDIT_KEY_NAME = "课程审计调用";
    private static final String FOREIGN_AUDIT_KEY_NAME = "其他应用审计调用";
    private static final String COURSE_OBJECT_TYPE = "course";
    private static final String AUDITED_COURSE_ID = "cpm-course-42";
    private static final String AUDITED_COURSE_TARGET = "课程 42";
    private static final String FOREIGN_AUDIT_EVENT = "OTHER_APPLICATION_EVENT";
    private static final String FOREIGN_AUDIT_TARGET = "其他应用事件";
    private static final String ALTERED_AUDIT_TARGET = "课程 42 变更";

    // API 目录及兼容契约
    private static final OperationInput APPROVE_ORDER = new OperationInput("approve-order", "通过订单", Method.POST, "/orders/{id}/approve", true);
    private static final OperationInput DISABLED_APPROVAL = new OperationInput(APPROVE_ORDER.code(), "批准订单", Method.POST, APPROVE_ORDER.route(), false);
    private static final OperationInput SECOND_OPERATION = new OperationInput("other", "另一个 API", Method.GET, "/orders", true);
    private static final ImportInput CATALOG_UPDATE = new ImportInput(1, List.of(DISABLED_APPROVAL, SECOND_OPERATION));
    private static final OperationInput ORDER_APPROVAL_BINDING = new OperationInput(
            "approveOrder", "审批", Method.POST, "/orders/{id}", true, ORDER_APPROVAL_AUTHORITY);
    private static final OperationInput BUILTIN_CATALOG_WRITE = new OperationInput("demo", "示例", Method.GET, "/demo", true);
    private static final Requests.Application BUILTIN_APP_RENAME = new Requests.Application("平台", "renamed", EMPTY_TEXT);
    private static final OperationInput CREATE_TERM = new OperationInput("createTerm", "新增学期", Method.POST, "/terms", true, CREATE_TERM_AUTHORITY);
    private static final OperationInput QUERY_AUDIT = new OperationInput("queryAuditLogs", "查审计", Method.GET, "/audit-logs", true, AUDIT_VIEW_AUTHORITY);
    private static final OperationInput READ_ORDER = new OperationInput("read-order", "订单", Method.GET, "/orders/{id}", true);
    private static final OperationInput UPDATED_READ_ORDER = new OperationInput(READ_ORDER.code(), "查看订单", READ_ORDER.method(), READ_ORDER.route(), true);
    private static final List<String> OBSOLETE_ADMIN_ROUTES = List.of("/roles", "/permissions", "/assignments", "/domains/copy", "/manifest");
    private static final int BUILTIN_CATALOG_MINIMUM = 60;

    // 状态、边界值与固定请求数据
    private static final Requests.Enabled DISABLED = new Requests.Enabled(false), ENABLED = new Requests.Enabled(true);
    private static final Requests.RateLimitUpdate LOWER_POSITIVE_RATE = new Requests.RateLimitUpdate(1);
    private static final Requests.RateLimitUpdate UNLIMITED_RATE = new Requests.RateLimitUpdate(0);
    private static final Requests.Webhook ROLE_CHANGE_WEBHOOK = new Requests.Webhook(
            GRANT_EVENT_HOOK_NAME, GRANT_EVENT_HOOK_URL, null, List.of(GRANT_EVENT), true);
    private static final String PENDING = "PENDING", APPROVE = "APPROVE", APPROVED = "APPROVED";
    private static final String REVOKE = "REVOKE", REVOKED = "REVOKED", SKIPPED = "SKIPPED";
    private static final String APPLICATION_SCOPE = "APPLICATION", DEPARTMENT_SCOPE = "DEPARTMENT";
    private static final int APPLICATION_GRANT_DURATION_DAYS = 30, EXPIRED_SECONDS_AGO = 1, EXPIRATION_BATCH_SIZE = 50;
    private static final int TOTP_REPLAY_STEP_OFFSET = 2, AUDIT_CHAIN_VERIFICATION_LIMIT = 10_000;
    private static final int APPLICATION_BLOCKED_MAXIMUM = 0, SINGLE_ASSIGNMENT_MAXIMUM = 1, INHERITANCE_LIMIT = 2;
    private static final Map<String, Object> EXACTLY_ONE = Map.of("minimum", 1, "maximum", 1);
    private static final Map<String, Object> REVERSED_BOUNDS = Map.of("minimum", 2, "maximum", 1);
    private static final long FIRST_ID_ABOVE_INT = 2_147_483_648L, SECOND_ID_ABOVE_INT = 2_147_483_649L;
    private static final String SUBJECT_QUERY_ID = "1";
    private static final List<Map<String, Object>> MALFORMED_CARDINALITY = List.of(
            Map.of(), Map.of("minimum", -1), Map.of("maximum", FIRST_ID_ABOVE_INT),
            Map.of("maximum", "4"), Map.of("minimum", 1.25), Map.of("maximum", 2, "kind", "LOCAL"),
            Map.of("maximum", 2, "kind", "DOMAIN"), Map.of("maximum", 2, "departmentId", 1),
            Map.of("maximum", 2, "applicationId", 0), Map.of("maximum", 2, "userId", "3"),
            Map.of("maximum", 2, "roleId", 1.5));
    private static final List<PermissionPairRule> PERMISSION_PAIR_RULES = List.of(
            new PermissionPairRule(MUTUAL_EXCLUSION, "leftPermissionId", "rightPermissionId"),
            new PermissionPairRule(CO_OCCURRENCE, "requiredPermissionId", "companionPermissionId"));
    private record PermissionPairRule(String type, String firstKey, String secondKey) {
        List<Map<String, Object>> invalidPairs(long first, long second) {
            return List.of(Map.of(firstKey, first), Map.of(secondKey, second),
                    Map.of(firstKey, first, secondKey, "2"), Map.of(firstKey, -1, secondKey, second), Map.of(firstKey, 1, secondKey, 1));
        }

        Map<String, Object> idsAboveIntRange() {
            return Map.of(firstKey, FIRST_ID_ABOVE_INT, secondKey, SECOND_ID_ABOVE_INT);
        }
    }
    private static final String CONFLICTING_PERMISSIONS_ROLE = "both";
    private static final String ABOVE_LIMIT_ROLE_PREFIX = "too-many-", BELOW_LIMIT_ROLE_PREFIX = "too-few-";
    private static final String ABOVE_LIMIT_ROLE_NAME = "上限", BELOW_LIMIT_ROLE_NAME = "下限";
    private static final String CONFLICTING_CHILD_CODE = "bad-child", CONFLICTING_CHILD_NAME = "冲突";
    private static final String EDITED_ISSUER_CODE = "edited", EDITED_ISSUER_NAME = "变更";
    private static final String PARENT_ROLE_CODE = "parent", ANCESTOR_ROLE_NAME = "查询", DIAMOND_PARENT_NAME = "父角色";
    private static final String INHERITING_ROLE_CODE = "third", INHERITING_ROLE_NAME = "新增继承";
    private static final int SCORE_BEFORE = 70, UPDATED_COURSE_SCORE = 80, UPDATED_CLASS_SCORE = 85;
    private static final Map<String, Object> CLASS_BEFORE = Map.of("note", AUDIT_NOTE_WITH_SEPARATOR, "score", SCORE_BEFORE);
    private static final Map<String, Object> CLASS_AFTER = Map.of("courseId", RELATED_COURSE_ID, "score", UPDATED_CLASS_SCORE);
    private static final Map<String, Integer> COURSE_BEFORE = Map.of("score", SCORE_BEFORE), COURSE_AFTER = Map.of("score", UPDATED_COURSE_SCORE);

    @Autowired private IdentityUseCase identity;
    @Autowired private com.melonhub.rbac.controller.ConsoleActionCatalog consoleCatalog;
    @Autowired private WebhookUseCase webhooks;
    private String operator;
    private long user;
    private long loginOne;
    private long loginTwo;
    private long pageOne;
    private long buttonOne;

    @BeforeEach
    void authorizationFixture() throws Exception {
        operator = login(account(AdminPrincipal.SUPER_ADMIN, null));
        user = r.user(new Requests.User(EMPLOYEE, GLOBAL_USER_PREFIX + suffix, EMPTY_TEXT, List.of()), null, ACTOR);
        loginOne = permission(a1, null, APP_LOGIN, PermissionKind.LOGIN);
        loginTwo = permission(a2, null, APP_LOGIN, PermissionKind.LOGIN);
        pageOne = permission(a1, loginOne, ORDERS_PAGE, PermissionKind.PAGE);
        buttonOne = permission(a1, pageOne, APPROVE_ORDER_BUTTON, PermissionKind.BUTTON);
    }

    @Test
    void oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());

        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.grantId").isNotEmpty());
        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(true))
                .andExpect(jsonPath("$.direct[0].code").value(APPROVE_ORDER_BUTTON))
                .andExpect(jsonPath("$.inherited[0].code").value(APP_LOGIN))
                .andExpect(jsonPath("$.inherited[1].code").value(ORDERS_PAGE));
        send(get(effectivePath(a2)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(true))
                .andExpect(jsonPath("$.direct.length()").value(1))
                .andExpect(jsonPath("$.direct[0].code").value(APP_LOGIN))
                .andExpect(jsonPath("$.inherited").isEmpty());

        send(delete(grantPath(role)), null).andExpect(status().isNoContent());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
    }

    @Test
    void globalGrantChangesQueueUserEventsOnlyForAffectedApplications() throws Exception {
        long unrelated = ((Number) r.application(new Requests.Application(OTHER_APP_NAME, OTHER_APP_PREFIX + suffix, EMPTY_TEXT), ACTOR)
                .get("id")).longValue();
        long parent = role(Set.of(loginTwo), Set.of());
        long child = role(Set.of(buttonOne), Set.of(parent));
        long firstHook = roleChangeHook(a1);
        long secondHook = roleChangeHook(a2);
        long unrelatedHook = roleChangeHook(unrelated);
        String externalId = GLOBAL_USER_PREFIX + suffix;

        send(put(grantPath(child)), Map.of()).andExpect(status().isOk());
        send(delete(grantPath(child)), null).andExpect(status().isNoContent());
        String roleCode = db.queryForObject("SELECT code FROM global_roles WHERE id=?", String.class, child);
        Map<String, List<Map<String, String>>> batch = Map.of("grants", List.of(Map.of("externalId", externalId, "roleCode", roleCode)));
        send(post(ROLE_GRANT_IMPORT), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1));
        send(post(ROLE_GRANT_IMPORT), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.unchanged").value(1));

        assertUserEvents(firstHook, a1, child, externalId);
        assertUserEvents(secondHook, a2, child, externalId);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM webhook_deliveries WHERE webhook_id=?", Long.class, unrelatedHook))
                .isZero();
    }

    private long roleChangeHook(long applicationId) {
        return ((Number) webhooks.create(applicationId, ROLE_CHANGE_WEBHOOK, ACTOR).get("id")).longValue();
    }

    private void assertUserEvents(long hook, long applicationId, long roleId, String externalId) throws Exception {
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

    @Test
    void invalidTreeEditsAreRejectedAndDisablingAnAncestorSuppressesDescendants() throws Exception {
        long submenu = permission(a1, pageOne, ORDER_DETAILS_PAGE, PermissionKind.PAGE);
        send(put(permissionPath(a1) + "/" + pageOne), input(submenu, ORDERS_PAGE, PermissionKind.PAGE, true))
                .andExpect(status().isConflict());
        send(put(permissionPath(a1) + "/" + pageOne), input(loginTwo, ORDERS_PAGE, PermissionKind.PAGE, true))
                .andExpect(status().isBadRequest());
        send(delete(permissionPath(a1) + "/" + pageOne), null).andExpect(status().isConflict());

        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk());
        send(put(permissionPath(a1) + "/" + pageOne), input(loginOne, ORDERS_PAGE, PermissionKind.PAGE, false))
                .andExpect(status().isOk());
        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(false))
                .andExpect(jsonPath("$.direct").isEmpty());
    }

    @Test
    void expiredGrantDoesNotContributeInheritedRolePermissions() throws Exception {
        long parent = role(Set.of(buttonOne), Set.of());
        long child = role(Set.of(), Set.of(parent));
        send(put(grantPath(child)), java.util.Map.of()).andExpect(status().isOk());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        com.melonhub.rbac.entity.GlobalRoleGrant current = persistence.createQuery(
                "select g from GlobalRoleGrant g where g.userId=:u and g.roleId=:r", com.melonhub.rbac.entity.GlobalRoleGrant.class)
                .setParameter("u", user).setParameter("r", child).getSingleResult();
        current.grant(ACTOR, java.time.Instant.now().minusSeconds(EXPIRED_SECONDS_AGO));
        persistence.flush();
        persistence.clear();

        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(false));
        assertThat(governance.expireAssignments(EXPIRATION_BATCH_SIZE)).isPositive();
        assertThat(governance.expireAssignments(EXPIRATION_BATCH_SIZE)).isZero();
        send(get(grantsPath()), null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void scopedManagersAndApplicationKeysCannotWriteGlobalRoles() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        String key = (String) r.createKey(a1, new Requests.ApiKey(SCOPED_TEST_KEY_NAME, null), ACTOR).get("apiKey");
        RoleInput body = new RoleInput(SCOPED_ROLE_CODE, SCOPED_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of(buttonOne));
        mvc.perform(put(ROLES + "/" + role).header(AUTHORIZATION_HEADER, scoped)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isForbidden());
        mvc.perform(get(BUSINESS_DEPARTMENTS).header(APPLICATION_KEY_HEADER, key)).andExpect(status().isOk());
        mvc.perform(put(ROLES + "/" + role).header(APPLICATION_KEY_HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isUnauthorized());
    }

    @Test
    void aPlatformOperatorWithGeneralRoleFunctionsCannotDelegateConsoleAdministration() throws Exception {
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long manageAccounts = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, MANAGE_CREDENTIALS_PERMISSION);
        long parent = role(Set.of(manageAccounts), Set.of());
        long inherited = role(Set.of(buttonOne), Set.of(parent));
        String limitedOperator = login(account(AdminPrincipal.ADMIN, null));
        RoleInput mutation = new RoleInput(DELEGATION_ATTEMPT_PREFIX + suffix, DELEGATED_ADMIN_ROLE_NAME, EMPTY_TEXT, true, Set.of(parent), Set.of(buttonOne));
        mvc.perform(post(ROLES).header(AUTHORIZATION_HEADER, limitedOperator)
                .contentType(MediaType.APPLICATION_JSON).content(json(mutation))).andExpect(status().isForbidden());
        mvc.perform(put(grantPath(inherited)).header(AUTHORIZATION_HEADER, limitedOperator)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        send(get(grantsPath()), null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void globalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignments() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String firstKey = (String) r.createKey(a1, new Requests.ApiKey(ACCESS_REQUEST_KEY_NAME, null), ACTOR).get("apiKey");
        String caller = GLOBAL_USER_PREFIX + suffix;
        long requestId = responseId(mvc.perform(post(ACCESS_REQUESTS).header(APPLICATION_KEY_HEADER, firstKey)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("externalId", caller,
                        "roleId", role, "reason", ACCESS_REQUEST_REASON, "durationDays", APPLICATION_GRANT_DURATION_DAYS))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        send(get(GOVERNANCE).param("status", PENDING), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].applicationIds.length()").value(2));
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        mvc.perform(get(GOVERNANCE).header(AUTHORIZATION_HEADER, scoped).param("status", PENDING))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        String decision = GOVERNANCE + "/" + requestId + DECISION;
        Map<String, Object> approval = Map.of("decision", APPROVE, "applicationIds", List.of(a1, a2));
        mvc.perform(post(decision).header(AUTHORIZATION_HEADER, scoped).contentType(MediaType.APPLICATION_JSON).content(json(approval)))
                .andExpect(status().isForbidden());
        send(post(decision), Map.of("decision", APPROVE, "applicationIds", List.of(a1))).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(post(decision), approval).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(APPROVED))
                .andExpect(jsonPath("$.grantId").isNotEmpty()).andExpect(jsonPath("$.expiresAt").isNotEmpty());
        send(post(decision), approval).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        Map<String, Object> review = Map.of("userId", user, "roleId", role, "reason", ACCESS_REVIEW_REASON);
        long oldReviewId = responseId(send(post(GOVERNANCE + REVIEWS), review).andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationIds.length()").value(2)).andReturn().getResponse().getContentAsByteArray());
        String oldReview = GOVERNANCE + "/" + oldReviewId + DECISION;
        Map<String, Object> revoke = Map.of("decision", REVOKE, "applicationIds", List.of(a1, a2));
        mvc.perform(post(oldReview).header(AUTHORIZATION_HEADER, scoped).contentType(MediaType.APPLICATION_JSON).content(json(revoke)))
                .andExpect(status().isForbidden());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(post(oldReview), revoke).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(SKIPPED));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        long currentReviewId = responseId(send(post(GOVERNANCE + REVIEWS), review).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        send(post(GOVERNANCE + "/" + currentReviewId + DECISION), revoke).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(REVOKED));
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
    }

    private long responseId(byte[] response) throws Exception {
        return mapper.readTree(response).get("id").asLong();
    }

    @Test
    void catalogImportsAreIncrementalAndDecisionTracksCurrentMapping() throws Exception {
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk());
        String catalogPath = catalogPath(a1);
        send(get(userApplicationPath(a1) + API_DECISION).param("operation", APPROVE_ORDER.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));

        MockHttpServletResponse response = send(post(catalogPath), APPROVE_ORDER).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        send(put(catalogPath + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of(loginTwo)))
                .andExpect(status().isBadRequest());
        send(put(catalogPath + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        send(get(userApplicationPath(a1) + API_DECISION).param("operation", APPROVE_ORDER.code()), null)
                .andExpect(jsonPath("$.allowed").value(true));

        send(post(catalogPath + CATALOG_PREVIEW), CATALOG_UPDATE).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].change").value("UPDATE")).andExpect(jsonPath("$[1].change").value("CREATE"));
        send(post(catalogPath + CATALOG_IMPORT), CATALOG_UPDATE).andExpect(status().isOk());
        send(post(catalogPath + CATALOG_PREVIEW), CATALOG_UPDATE).andExpect(jsonPath("$[0].change").value("UNCHANGED"))
                .andExpect(jsonPath("$[1].change").value("UNCHANGED"));
        send(get(catalogPath), null).andExpect(jsonPath("$[0].permissionIds[0]").value(buttonOne))
                .andExpect(jsonPath("$[1].code").value(SECOND_OPERATION.code()));
        send(get(userApplicationPath(a1) + API_DECISION).param("operation", APPROVE_ORDER.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));
        send(delete(catalogPath + "/" + operation), null).andExpect(status().isConflict());
    }

    @Test
    void signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses() throws Exception {
        String firstAppCode = FIRST_APP_PREFIX + suffix;
        String secondAppCode = SECOND_APP_PREFIX + suffix;
        String username = SHARED_IDENTITY_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(SHARED_IDENTITY_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long assignment = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        MockHttpServletRequestBuilder login = post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(firstAppCode, secondAppCode))));
        mvc.perform(login).andExpect(status().isForbidden());
        long second = role(Set.of(loginTwo), Set.of());
        send(put(grantPath(second)), Map.of()).andExpect(status().isOk());
        MockHttpServletResponse reply = mvc.perform(login).andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(reply.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isBadRequest());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, firstAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions[0]").value(ORDERS_PAGE))
                .andExpect(jsonPath("$.permissions[1]").value(APPROVE_ORDER_BUTTON));
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, secondAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions").isEmpty());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, ConsoleIdentityUseCase.APPLICATION_CODE))
                .andExpect(status().isUnauthorized());

        String catalog = catalogPath(a1);
        MockHttpServletResponse op = send(post(catalog), ORDER_APPROVAL_BINDING)
                .andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(op.getContentAsByteArray()).get("id").asLong();
        MockHttpServletRequestBuilder single = get(IDENTITY_API_PERMISSIONS + "/" + ORDER_APPROVAL_AUTHORITY).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, firstAppCode);
        MockHttpServletRequestBuilder list = get(IDENTITY_API_PERMISSIONS).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, firstAppCode);
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        send(put(catalog + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value(ORDER_APPROVAL_AUTHORITY));
        send(put(catalog + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of()))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        String applicationStatus = ADMIN_APPLICATIONS + "/" + a2 + STATUS;
        MockHttpServletRequestBuilder secondAudience = get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, secondAppCode);
        send(patch(applicationStatus), DISABLED).andExpect(status().isOk());
        mvc.perform(login).andExpect(status().isForbidden());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        send(patch(applicationStatus), ENABLED).andExpect(status().isOk());
        mvc.perform(secondAudience).andExpect(status().isOk());
        send(delete(grantPath(second)), null).andExpect(status().isNoContent());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        mvc.perform(post(IDENTITY_LOGOUT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isNoContent());
        mvc.perform(list).andExpect(status().isUnauthorized());
    }

    @Test
    void consoleSignsInAsUnifiedUserAndChecksItsApplicationPermissionForEveryRequest() throws Exception {
        String username = CONSOLE_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(CONSOLE_USER_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        long login = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, CONSOLE_LOGIN_PERMISSION);
        long view = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, AUTHORIZATION_VIEW_PERMISSION);
        Map<String, String> loginBody = java.util.Map.of("username", username, "password", PASSWORD);
        send(post(CONSOLE_LOGIN), loginBody).andExpect(status().isForbidden());

        long loginRole = role(Set.of(login), Set.of());
        send(put(grantPath(loginRole)), java.util.Map.of()).andExpect(status().isOk());
        MockHttpServletResponse response = send(post(CONSOLE_LOGIN), loginBody).andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(user)).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user));
        mvc.perform(get(CONSOLE_PERMISSIONS).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());

        long viewRole = role(Set.of(view), Set.of());
        send(put(grantPath(viewRole)), java.util.Map.of()).andExpect(status().isOk());
        mvc.perform(get(CONSOLE_PERMISSIONS).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());
        mvc.perform(get(LEGACY_ADMIN_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isUnauthorized());
        mvc.perform(get(ROLES).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        db.update("INSERT INTO console_operator_scopes (user_id, scope_kind) VALUES (?, 'PLATFORM')", user);
        mvc.perform(get(ROLES).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());
        mvc.perform(post(ROLES).header(AUTHORIZATION_HEADER, token)
                .contentType(MediaType.APPLICATION_JSON).content(json(new RoleInput(DENIED_ROLE_PREFIX + suffix, DENIED_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of()))))
                .andExpect(status().isForbidden());
        long configure = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, AUTHORIZATION_CONFIG_PERMISSION);
        long configureRole = role(Set.of(configure), Set.of());
        send(put(grantPath(configureRole)), Map.of()).andExpect(status().isOk());
        mvc.perform(post(ROLES).header(AUTHORIZATION_HEADER, token)
                .contentType(MediaType.APPLICATION_JSON).content(json(new RoleInput(CREATED_ROLE_PREFIX + suffix, CREATED_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of()))))
                .andExpect(status().isCreated());

        long roleManage = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, ROLE_MANAGE_PERMISSION);
        long scopeRole = role(Set.of(roleManage), Set.of());
        send(put(grantPath(scopeRole)), Map.of()).andExpect(status().isOk());
        long scopedUser = identity.provisionUser(new Requests.User(DEPARTMENT_ADMIN_NAME, SCOPED_CONSOLE_PREFIX + suffix, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        mvc.perform(put(consoleScopePath(scopedUser))
                        .header(AUTHORIZATION_HEADER, token).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", DEPARTMENT_SCOPE, "targetId", d1))))
                .andExpect(status().isNoContent());
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());

        send(delete(grantPath(viewRole)), null).andExpect(status().isNoContent());
        mvc.perform(get(CONSOLE_PERMISSIONS).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(post(CONSOLE_LOGOUT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isNoContent());
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isUnauthorized());
    }

    private long consolePermission(String code) {
        return db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code=?
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE, code);
    }

    @Test
    void consoleCatalogSupportsClassProxiesUsedByLayerLogging() {
        var proxy = new org.springframework.aop.framework.ProxyFactory(consoleCatalog);
        proxy.setProxyTargetClass(true);
        assertThat(proxy.getProxy()).isInstanceOf(com.melonhub.rbac.controller.ConsoleActionCatalog.class);
    }

    @Test
    void consoleCatalogReflectsRealMenuButtonChecksAndProtectsBuiltins() throws Exception {
        long app = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        String base = authorizationApplicationPath(app);
        var catalog = mapper.readTree(send(get(base + API_CATALOG), null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(catalog.size()).isGreaterThan(BUILTIN_CATALOG_MINIMUM);
        boolean foundImport = false, foundView = false, foundDecision = false;
        for (var operation : catalog) {
            String path = operation.get("route").asText();
            var ids = operation.get("permissionIds");
            if (path.endsWith(ROLE_GRANT_IMPORT_SUFFIX)) {
                foundImport = true;
                assertThat(operation.get("allRequired").asBoolean()).isTrue();
                assertThat(Set.of(ids.get(0).asLong(), ids.get(1).asLong()))
                        .containsExactlyInAnyOrder(consolePermission(AUTHORIZATION_IMPORT_PERMISSION), consolePermission(AUTHORIZATION_ASSIGN_PERMISSION));
            } else if (path.equals(AUTHORIZED_APPLICATIONS)) {
                foundView = true;
                assertThat(ids.get(0).asLong()).isEqualTo(consolePermission(AUTHORIZATION_VIEW_PERMISSION));
            } else if (path.contains("governance") && ids.size() == 2) {
                foundDecision = true;
                assertThat(operation.get("allRequired").asBoolean()).isFalse();
            }
        }
        assertThat(foundImport && foundView && foundDecision).isTrue();
        assertThat(db.queryForObject("SELECT kind FROM application_permissions WHERE id=?", String.class,
                consolePermission(ORGANIZATION_VIEW_PERMISSION))).isEqualTo("MENU");
        assertThat(db.queryForObject("SELECT parent_id FROM application_permissions WHERE id=?", Long.class,
                consolePermission(USER_STATUS_PERMISSION))).isEqualTo(consolePermission(USERS_MENU_PERMISSION));
        send(post(base + API_CATALOG), BUILTIN_CATALOG_WRITE)
                .andExpect(status().isConflict());
        send(delete(base + "/permissions/" + consolePermission(USER_STATUS_PERMISSION)), null).andExpect(status().isConflict());
        send(patch(ADMIN_APPLICATIONS + "/" + app + STATUS), DISABLED).andExpect(status().isConflict());
        send(put(ADMIN_APPLICATIONS + "/" + app), BUILTIN_APP_RENAME)
                .andExpect(status().isConflict());
    }

    @Test
    void authorizationReaderCanSelectOnlyItsApplicationWithoutOrganizationRead() throws Exception {
        String username = AUTHORIZATION_READER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(AUTHORIZATION_READER_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long roleId = role(Set.of(consolePermission(AUTHORIZATION_VIEW_PERMISSION), consolePermission(USER_STATUS_PERMISSION)), Set.of());
        send(put(grantPath(roleId)), Map.of()).andExpect(status().isOk());
        send(put(consoleScopePath(user)), Map.of("kind", APPLICATION_SCOPE, "targetId", a1))
                .andExpect(status().isNoContent());
        var response = send(post(CONSOLE_LOGIN), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get(AUTHORIZED_APPLICATIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(a1)).andExpect(jsonPath("$[0].owner").doesNotExist())
                .andExpect(jsonPath("$[0].activeKeyCount").doesNotExist());
        mvc.perform(get(ADMIN_APPLICATIONS).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(get(permissionPath(a2)).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isForbidden());
        mvc.perform(patch(ADMIN_USERS + "/" + user + STATUS).header(AUTHORIZATION_HEADER, token)
                .contentType(MediaType.APPLICATION_JSON).content(json(DISABLED))).andExpect(status().isForbidden());
        mvc.perform(delete(ADMIN_USERS + "/" + user + SESSIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isForbidden());
    }

    @Test
    void unifiedApplicationAdministratorManagesOnlyItsAssignedApplication() throws Exception {
        user = identity.provisionUser(new Requests.User(APPLICATION_ADMIN_NAME, APPLICATION_ADMIN_USERNAME, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long applicationManage = db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code='application.manage'
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        long roleId = role(Set.of(applicationManage, consolePermission(ORGANIZATION_VIEW_PERMISSION)), Set.of());
        send(put(grantPath(roleId)), Map.of()).andExpect(status().isOk());
        send(put(consoleScopePath(user)), Map.of("kind", APPLICATION_SCOPE, "targetId", a1))
                .andExpect(status().isNoContent());
        MockHttpServletResponse response = send(post(CONSOLE_LOGIN), Map.of("username", APPLICATION_ADMIN_USERNAME, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        mvc.perform(get(ADMIN_USERS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(ADMIN_DEPARTMENTS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        com.melonhub.rbac.dto.Requests.Application allowed = new Requests.Application(UPDATED_APP_NAME, FIRST_APP_PREFIX + suffix, EMPTY_TEXT);
        com.melonhub.rbac.dto.Requests.Application other = new Requests.Application(CROSS_SCOPE_APP_NAME, SECOND_APP_PREFIX + suffix, EMPTY_TEXT);
        com.melonhub.rbac.dto.Requests.Application additional = new Requests.Application(NEW_APP_NAME, NEW_APP_PREFIX + suffix, EMPTY_TEXT);
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a1).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(allowed)))
                .andExpect(status().isOk());
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a2).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(other)))
                .andExpect(status().isForbidden());
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a1 + RATE_LIMIT).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(LOWER_POSITIVE_RATE)))
                .andExpect(status().isOk());
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a2 + RATE_LIMIT).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(UNLIMITED_RATE)))
                .andExpect(status().isForbidden());
        mvc.perform(get(ADMIN_APPLICATIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(a1))
                .andExpect(jsonPath("$[0].rateLimit").value(LOWER_POSITIVE_RATE.perSecond()));
        mvc.perform(patch(ADMIN_APPLICATIONS + "/" + a2 + STATUS).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(DISABLED)))
                .andExpect(status().isForbidden());
        mvc.perform(delete(ADMIN_APPLICATIONS + "/" + a2).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(post(ADMIN_APPLICATIONS).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(additional)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a1)).isEqualTo(allowed.name());
        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a2)).isEqualTo(SECOND_APP_ORIGINAL_NAME);
        assertThat(db.queryForObject("SELECT enabled FROM applications WHERE id=?", Boolean.class, a2)).isTrue();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM applications WHERE code=?", Long.class, additional.code())).isZero();
    }

    @Test
    void courseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNames() throws Exception {
        String username = COURSE_CONTRACT_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(COURSE_CONTRACT_USER_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long course = ((Number) r.application(new Requests.Application(COURSE_APP_NAME, COURSE_APP_CODE, EMPTY_TEXT), ACTOR)
                .get("id")).longValue();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long uiMenu = permission(course, login, COURSE_MENU_PERMISSION, PermissionKind.MENU);
        long authority = permission(course, login, CREATE_TERM_AUTHORITY, PermissionKind.PAGE);
        String catalogPath = catalogPath(course);
        MockHttpServletResponse operationResponse = send(post(catalogPath), CREATE_TERM).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(operationResponse.getContentAsByteArray()).get("id").asLong();
        String mappingPath = catalogPath + "/" + operation + PERMISSION_RESOURCES;
        send(put(mappingPath), new PermissionMapping(Set.of(authority))).andExpect(status().isOk());
        long adminRole = db.queryForObject("SELECT id FROM global_roles WHERE code='course.admin'", Long.class);
        RoleInput role = new RoleInput(COURSE_ADMIN_ROLE_CODE, COURSE_ADMIN_ROLE_NAME, COURSE_ADMIN_ROLE_DESCRIPTION, true, Set.of(), Set.of(login, uiMenu, authority));
        send(put(ROLES + "/" + adminRole), role).andExpect(status().isOk());
        send(put(grantPath(adminRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder loginRequest = post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(COURSE_APP_CODE))));
        MockHttpServletResponse response = mvc.perform(loginRequest).andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        MockHttpServletResponse identityResponse = mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andReturn().getResponse();
        Map<String, Object> identityBody = mapper.readValue(identityResponse.getContentAsByteArray(),
                new com.fasterxml.jackson.core.type.TypeReference<>() { });
        assertThat(identityBody.get("roles")).isEqualTo(List.of(COURSE_ADMIN_ROLE_CODE));
        assertThat(identityBody.get("permissions")).isEqualTo(List.of(COURSE_MENU_PERMISSION));
        mvc.perform(get(IDENTITY_API_PERMISSIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value(CREATE_TERM_AUTHORITY));
        mvc.perform(get(IDENTITY_API_PERMISSIONS + "/" + CREATE_TERM_AUTHORITY).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(IDENTITY_API_PERMISSIONS + "/" + COURSE_MENU_PERMISSION).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isNotFound());
        send(put(mappingPath), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get(IDENTITY_API_PERMISSIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        mvc.perform(get(IDENTITY_API_PERMISSIONS + "/" + CREATE_TERM_AUTHORITY).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    }

    @Test
    void courseDirectoryUsesGlobalPermissions() throws Exception {
        String username = DIRECTORY_FIXTURE_PREFIX + suffix;
        long department = r.department(new Requests.Department(DIRECTORY_DEPARTMENT_NAME, DIRECTORY_FIXTURE_PREFIX + suffix), null, ACTOR);
        user = identity.provisionUser(new Requests.User(DIRECTORY_USER_NAME, username, EMPTY_TEXT, List.of(department)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long directory = permission(course, login, COURSE_DIRECTORY_PERMISSION, PermissionKind.PAGE);
        long courseMenu = permission(course, login, COURSE_MENU_PERMISSION, PermissionKind.MENU);
        long loginRole = role(Set.of(courseMenu), Set.of());
        long directoryRole = role(Set.of(directory), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String members = IDENTITY_DEPARTMENTS + "/" + department + "/users";
        MockHttpServletRequestBuilder menu = get(IDENTITY_PERMISSIONS + "/" + COURSE_MENU_PERMISSION).header(AUTHORIZATION_HEADER, token);

        mvc.perform(get(IDENTITY_DEPARTMENTS).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        send(put(grantPath(directoryRole)), Map.of()).andExpect(status().isOk());
        mvc.perform(get(IDENTITY_DEPARTMENTS).header(AUTHORIZATION_HEADER, token).param("keyword", DIRECTORY_FIXTURE_PREFIX + suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(department));
        mvc.perform(get(members).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(username));
        mvc.perform(get(IDENTITY_DEPARTMENTS + "/" + d1 + "/users").header(AUTHORIZATION_HEADER, token).param("keyword", username))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(members).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                .andExpect(status().isUnauthorized());
        send(delete(grantPath(directoryRole)), null).andExpect(status().isNoContent());
        mvc.perform(get(members).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
    }

    @Test
    void courseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScope() throws Exception {
        String username = AUDIT_USER_PREFIX + suffix;
        long department = r.department(new Requests.Department(AUDIT_SCOPE_DEPARTMENT_NAME, AUDIT_SCOPE_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        user = identity.provisionUser(new Requests.User(AUDIT_VIEWER_NAME, username, EMPTY_TEXT, List.of(department, d1)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long audit = permission(course, login, AUDIT_VIEW_AUTHORITY, PermissionKind.PAGE);
        long loginRole = role(Set.of(login), Set.of());
        long auditRole = role(Set.of(audit), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(auditRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String scope = userApplicationPath(course) + AUDIT_SCOPE;
        String catalogPath = catalogPath(course);
        long operation = responseId(send(post(catalogPath),
                QUERY_AUDIT)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        String mapping = catalogPath + "/" + operation + PERMISSION_RESOURCES;
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        r.audit(username, SCORE_CHANGE_EVENT, OTHER_DEPARTMENT_TARGET, d1, course);
        r.audit(username, SCORE_CHANGE_EVENT, OTHER_APP_NAME, department, a1);
        r.audit(username, PLATFORM_ROLE_UPDATE_EVENT, PLATFORM_AUDIT_TARGET, department, course);
        String key = (String) r.createKey(course, new Requests.ApiKey(AUDIT_WRITE_KEY_NAME, null), ACTOR).get("apiKey");
        Map<String, Object> event = Map.of("requestId", java.util.UUID.randomUUID().toString(),
                "type", SCORE_CHANGE_EVENT, "objectType", CLASS_OBJECT_TYPE, "objectId", AUDITED_CLASS_ID, "target", OWN_DEPARTMENT_TARGET,
                "departmentId", department, "before", CLASS_BEFORE,
                "after", CLASS_AFTER);
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content(json(event)))
                .andExpect(status().isCreated());
        HashMap<String, Object> changedDepartment = new java.util.HashMap<>(event);
        changedDepartment.put("departmentId", d1);
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content(json(changedDepartment))).andExpect(status().isConflict());
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());

        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(course)));
        mvc.perform(put(scope).header(AUTHORIZATION_HEADER, scoped).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("departmentIds", List.of(department))))).andExpect(status().isForbidden());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        send(get(scope), null).andExpect(status().isOk()).andExpect(jsonPath("$.departmentIds[0]").value(department));
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).param("actorId", Long.toString(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].target").value(OWN_DEPARTMENT_TARGET))
                .andExpect(jsonPath("$.items[0].before.note").value(AUDIT_NOTE_WITH_SEPARATOR))
                .andExpect(jsonPath("$.items[0].after.score").value(UPDATED_CLASS_SCORE))
                .andExpect(jsonPath("$.items[0].courseId").value(RELATED_COURSE_ID))
                .andExpect(jsonPath("$.items[0].classId").value(AUDITED_CLASS_ID));
        send(put(mapping), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of())).andExpect(status().isNoContent());
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());
    }

    private long courseApplication() {
        return ((Number) r.application(new Requests.Application(COURSE_APP_NAME, COURSE_APP_CODE, EMPTY_TEXT), ACTOR)
                .get("id")).longValue();
    }

    private String courseToken(String username) throws Exception {
        MockHttpServletResponse response = mvc.perform(post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(COURSE_APP_CODE)))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
    }

    @Test
    void unifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredential() throws Exception {
        String username = PASSWORD_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(PASSWORD_USER_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long firstRole = role(Set.of(this.loginOne), Set.of());
        long secondRole = role(Set.of(this.loginTwo), Set.of());
        send(put(grantPath(firstRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(secondRole)), Map.of()).andExpect(status().isOk());

        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long consoleLogin = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, CONSOLE_LOGIN_PERMISSION);
        long consoleRole = role(Set.of(consoleLogin), Set.of());
        send(put(grantPath(consoleRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder appLogin = post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(FIRST_APP_PREFIX + suffix, SECOND_APP_PREFIX + suffix))));
        String appToken = BEARER_PREFIX + mapper.readTree(mvc.perform(appLogin).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        MockHttpServletResponse consoleLoginResponse = send(post(CONSOLE_LOGIN), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String consoleToken = BEARER_PREFIX + mapper.readTree(consoleLoginResponse.getContentAsByteArray()).get("accessToken").asText();

        mvc.perform(put(CONSOLE_PASSWORD).header(AUTHORIZATION_HEADER, consoleToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.PasswordChange(PASSWORD, REPLACEMENT_PASSWORD))))
                .andExpect(status().isNoContent());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, appToken).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, consoleToken)).andExpect(status().isUnauthorized());
        mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", REPLACEMENT_PASSWORD))))
                .andExpect(status().isOk());
    }

    @Test
    void unifiedConsoleTotpRequiresAndConsumesEachCodeOnceAcrossSessions() throws Exception {
        String username = MFA_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(MFA_USER_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long consoleLogin = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, CONSOLE_LOGIN_PERMISSION);
        long consoleRole = role(Set.of(consoleLogin), Set.of());
        send(put(grantPath(consoleRole)), Map.of()).andExpect(status().isOk());
        MockHttpServletResponse loggedIn = send(post(CONSOLE_LOGIN), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String firstToken = BEARER_PREFIX + mapper.readTree(loggedIn.getContentAsByteArray()).get("accessToken").asText();

        MockHttpServletResponse setup = mvc.perform(post(CONSOLE_MFA_SETUP).header(AUTHORIZATION_HEADER, firstToken))
                .andExpect(status().isOk()).andReturn().getResponse();
        String secret = mapper.readTree(setup.getContentAsByteArray()).get("secret").asText();
        long step = com.melonhub.rbac.security.Totp.currentStep();
        String code = com.melonhub.rbac.security.Totp.codeAt(secret, step);
        mvc.perform(post(CONSOLE_MFA_CONFIRM).header(AUTHORIZATION_HEADER, firstToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("code", code))))
                .andExpect(status().isOk());
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, firstToken)).andExpect(status().isUnauthorized());

        mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
        mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD, "mfaCode", code))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_INVALID"));
        long loginStep = com.melonhub.rbac.security.Totp.currentStep();
        db.update("UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?", loginStep - TOTP_REPLAY_STEP_OFFSET, user);
        String loginCode = com.melonhub.rbac.security.Totp.codeAt(secret, loginStep);
        MockHttpServletResponse secondLogin = mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD, "mfaCode", loginCode))))
                .andExpect(status().isOk()).andReturn().getResponse();
        String secondToken = BEARER_PREFIX + mapper.readTree(secondLogin.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD, "mfaCode", loginCode))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_INVALID"));
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, secondToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaEnabled").value(true));

        long nextStep = com.melonhub.rbac.security.Totp.currentStep();
        db.update("UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?", nextStep - TOTP_REPLAY_STEP_OFFSET, user);
        String disableCode = com.melonhub.rbac.security.Totp.codeAt(secret, nextStep);
        mvc.perform(post(CONSOLE_MFA_DISABLE).header(AUTHORIZATION_HEADER, secondToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "code", disableCode))))
                .andExpect(status().isOk());
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, secondToken)).andExpect(status().isUnauthorized());
        MockHttpServletResponse finalLogin = mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse();
        String finalToken = BEARER_PREFIX + mapper.readTree(finalLogin.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get(CONSOLE_ME).header(AUTHORIZATION_HEADER, finalToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaEnabled").value(false));
    }

    private long permission(long app, Long parent, String code, PermissionKind kind) throws Exception {
        MockHttpServletResponse response = send(post(permissionPath(app)), input(parent, code, kind, true)).andExpect(status().isCreated())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    private long role(Set<Long> permissions, Set<Long> parents) throws Exception {
        RoleInput body = new RoleInput(ROLE_CODE_PREFIX + java.util.UUID.randomUUID(), ROLE_NAME, EMPTY_TEXT, true, parents, permissions);
        MockHttpServletResponse response = send(post(ROLES), body).andExpect(status().isCreated()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    private org.springframework.test.web.servlet.ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header(AUTHORIZATION_HEADER, operator);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        return mvc.perform(request);
    }

    private PermissionInput input(Long parent, String code, PermissionKind kind, boolean enabled) {
        return new PermissionInput(parent, code, code, kind, null, 0, enabled);
    }

    private String authorizationApplicationPath(long app) { return AUTHORIZED_APPLICATIONS + "/" + app; }
    private String userApplicationPath(long app) { return AUTHORIZATION + "/users/" + user + "/applications/" + app; }
    private String consoleScopePath(long id) { return AUTHORIZATION + "/console-operators/" + id + "/scope"; }
    private String catalogPath(long app) { return authorizationApplicationPath(app) + API_CATALOG; }
    private String grantsPath() { return AUTHORIZATION + "/users/" + user + "/roles"; }
    private String permissionPath(long app) { return authorizationApplicationPath(app) + PERMISSION_RESOURCES; }
    private String grantPath(long role) { return grantsPath() + "/" + role; }
    private String effectivePath(long app) { return userApplicationPath(app) + PERMISSION_RESOURCES; }

    @Autowired private jakarta.persistence.EntityManager persistence;

    @Test
    void signedUserIsEncryptedAndTamperingFailsClosed() throws Exception {
        String value = db.queryForObject("select name from users where id=?", String.class, user);
        org.assertj.core.api.Assertions.assertThat(value != null && value.startsWith("enc:")).isTrue();
        db.update("update users set email='changed' where id=?", user);
        persistence.clear();
        send(get(ADMIN_USERS), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INTEGRITY_CONFLICT));
    }

    @Test
    void removalOfSignedPermissionIsDetected() throws Exception {
        long id = role(Set.of(loginOne, buttonOne), Set.of());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        db.update("delete from global_role_permissions where role_id=? and permission_id=?", id, buttonOne);
        persistence.clear();
        send(get(effectivePath(a1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INTEGRITY_CONFLICT));
    }

    @Test
    void changedExpiryCannotHideInvalidSignature() throws Exception {
        long role = role(Set.of(loginOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        db.update("update global_role_grants set expires_at=current_timestamp-interval 1 day where user_id=?", user);
        persistence.clear();
        send(get(effectivePath(a1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INTEGRITY_CONFLICT));
    }

    private long constraint(String scope, String type, Map<String, Object> params) throws Exception {
        byte[] body = send(post(CONSTRAINTS), Map.of("scope", scope, "type", type,
                "enabled", true, "params", params)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray();
        return mapper.readTree(body).get("id").asLong();
    }

    @Test
    void simultaneousCompanionsAndRemovalUseFinalSet() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        long rule = constraint(USER_ROLE_SCOPE, CO_OCCURRENCE, Map.of("requiredRoleId", a, "companionRoleId", b));
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CO_OCCURRENCE_CONFLICT))
                .andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(grantsPath()), Map.of("roleIds", List.of(a, b)))
                .andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isConflict());
        send(get(CONSTRAINT_STATUS).param("userId", Long.toString(user)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
        send(put(CONSTRAINTS + "/" + rule + CONSTRAINT_ENABLED), Map.of("enabled", false)).andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isNoContent());
        send(delete(CONSTRAINTS + "/" + rule), null).andExpect(status().isOk());
    }

    @Test
    void rolePermissionConflictAndCompanionAreCheckedOnBothSides() throws Exception {
        constraint(ROLE_PERMISSION_SCOPE, MUTUAL_EXCLUSION, Map.of("leftPermissionId", loginOne, "rightPermissionId", loginTwo));
        constraint(ROLE_PERMISSION_SCOPE, CO_OCCURRENCE, Map.of("requiredPermissionId", buttonOne, "companionPermissionId", pageOne));
        send(post(ROLES), new RoleInput(CONFLICTING_PERMISSIONS_ROLE, CONFLICTING_PERMISSIONS_ROLE, EMPTY_TEXT, true, Set.of(), Set.of(loginOne, loginTwo, buttonOne)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.violations.length()").value(2));
        role(Set.of(buttonOne, pageOne), Set.of());
    }

    @Test
    void perApplicationLimitAndInvalidBounds() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        constraint(USER_ROLE_SCOPE, CARDINALITY, Map.of("applicationId", a1, "maximum", APPLICATION_BLOCKED_MAXIMUM));
        send(put(grantPath(b)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CARDINALITY_CONFLICT));
        send(post(CONSTRAINTS), Map.of("scope", USER_ROLE_SCOPE, "type", CARDINALITY,
                "enabled", true, "params", REVERSED_BOUNDS)).andExpect(status().isBadRequest());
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

    @Test
    void registeredCheckerNeedsNoTableOrEngineChange() throws Exception {
        long role = role(Set.of(loginOne), Set.of());
        constraint(USER_ROLE_SCOPE, TIME_WINDOW, Map.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(TIME_WINDOW_CONFLICT));
    }

    @Test
    void applicationStatusDetectsExistingViolationAndExcludesOtherApplications() throws Exception {
        long assignment = role(Set.of(loginOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        constraint(USER_ROLE_SCOPE,CARDINALITY,Map.of("applicationId",a1,"maximum", APPLICATION_BLOCKED_MAXIMUM));
        send(get(CONSTRAINT_STATUS).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].code").value(CARDINALITY_CONFLICT));
        send(get(CONSTRAINT_STATUS).param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false,true})
    void exclusionRejectsEitherOrderAndSimultaneousGrant(boolean reverse) throws Exception {
        long left = role(Set.of(loginOne),Set.of());
        long right = role(Set.of(loginTwo),Set.of());
        constraint(USER_ROLE_SCOPE,MUTUAL_EXCLUSION,Map.of("leftRoleId",left,"rightRoleId",right));
        send(put(grantsPath()),Map.of("roleIds",List.of(left,right)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(put(grantPath(reverse ? right : left)),Map.of()).andExpect(status().isOk());
        send(put(grantPath(reverse ? left : right)),Map.of()).andExpect(status().isConflict());
    }

    @Test
    void cardinalityLowerAndUpperBoundsCoverBothRelationships() throws Exception {
        long first = role(Set.of(loginOne), Set.of());
        long other = role(Set.of(loginTwo), Set.of());
        constraint(USER_ROLE_SCOPE,CARDINALITY,EXACTLY_ONE);
        send(put(grantPath(first)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(other)), Map.of()).andExpect(status().isConflict());
        send(delete(grantPath(first)), null).andExpect(status().isConflict());
        constraint(ROLE_PERMISSION_SCOPE,CARDINALITY,EXACTLY_ONE);
        role(Set.of(pageOne), Set.of());
        send(post(ROLES), new RoleInput(ABOVE_LIMIT_ROLE_PREFIX + suffix, ABOVE_LIMIT_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of(loginOne, loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CARDINALITY_CONFLICT));
        send(post(ROLES), new RoleInput(BELOW_LIMIT_ROLE_PREFIX + suffix, BELOW_LIMIT_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CARDINALITY_CONFLICT));
    }

    @Test
    void malformedBoundsAndPairsAreRejectedBeforePersistence() throws Exception {
        for (Map<String, Object> params : MALFORMED_CARDINALITY) {
            send(post(CONSTRAINTS), Map.of("scope",USER_ROLE_SCOPE, "type",CARDINALITY, "params",params, "enabled",true))
                    .andExpect(status().isBadRequest());
        }
        for (PermissionPairRule rule : PERMISSION_PAIR_RULES) {
            for (Map<String, Object> params : rule.invalidPairs(loginOne, loginTwo)) {
                send(post(CONSTRAINTS), Map.of("scope", ROLE_PERMISSION_SCOPE, "type", rule.type(), "params", params, "enabled", true))
                        .andExpect(status().isBadRequest());
            }
            constraint(ROLE_PERMISSION_SCOPE, rule.type(), rule.idsAboveIntRange());
        }
        send(get(CONSTRAINTS), null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void statusChecksSubjectApplicationAndEnabledBoundaries() throws Exception {
        send(get(CONSTRAINT_STATUS), null).andExpect(status().isBadRequest());
        send(get(CONSTRAINT_STATUS).param("userId", SUBJECT_QUERY_ID).param("roleId", SUBJECT_QUERY_ID), null).andExpect(status().isBadRequest());
        long role = role(Set.of(loginOne), Set.of());
        long id = constraint(ROLE_PERMISSION_SCOPE, CARDINALITY, Map.of("roleId", role, "applicationId", a1, "maximum", APPLICATION_BLOCKED_MAXIMUM));
        constraint(ROLE_PERMISSION_SCOPE, CARDINALITY, Map.of("roleId", FIRST_ID_ABOVE_INT, "minimum", 0));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules.length()").value(1))
                .andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
        send(get(CONSTRAINT_STATUS).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(put(CONSTRAINTS + "/" + id + CONSTRAINT_ENABLED), Map.of("enabled", false)).andExpect(status().isOk());
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(role)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
    }
    @Autowired private com.melonhub.rbac.service.port.audit.AuditSealUseCase sealer;

    @Test
    @org.junit.jupiter.api.DisplayName("R25 POST /auth/audit-logs 按应用隔离幂等键并返回可查询的哈希审计记录")
    void writesIdempotentCourseAuditWithinItsApplication() throws Exception {
        String username = AUDIT_WRITER_PREFIX + suffix;
        long department = r.department(new Requests.Department(AUDIT_WRITER_DEPARTMENT_NAME, AUDIT_WRITER_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        long other = a2;
        user = identity.provisionUser(new Requests.User(AUDIT_WRITER_NAME, username, EMPTY_TEXT, List.of(department)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long audit = permission(course, login, AUDIT_VIEW_AUTHORITY, PermissionKind.PAGE);
        long loginRole = role(Set.of(login), Set.of());
        long auditRole = role(Set.of(audit), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(auditRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String scope = userApplicationPath(course) + AUDIT_SCOPE;
        String catalogPath = catalogPath(course);
        long operation = responseId(send(post(catalogPath),
                QUERY_AUDIT)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        String mapping = catalogPath + "/" + operation + PERMISSION_RESOURCES;
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        String courseKey = (String) r.createKey(course, new Requests.ApiKey(COURSE_AUDIT_KEY_NAME, null), ACTOR).get("apiKey");
        String otherKey = (String) r.createKey(other, new Requests.ApiKey(FOREIGN_AUDIT_KEY_NAME, null), ACTOR).get("apiKey");
        String requestId = java.util.UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("requestId", requestId, "type", SCORE_CHANGE_EVENT, "objectType", COURSE_OBJECT_TYPE,
                "objectId", AUDITED_COURSE_ID, "target", AUDITED_COURSE_TARGET, "departmentId", department, "before", COURSE_BEFORE, "after", COURSE_AFTER);

        r.audit(username, FOREIGN_AUDIT_EVENT, FOREIGN_AUDIT_TARGET, department, other);
        Long otherEventId = db.queryForObject("SELECT MAX(id) FROM audit_events WHERE application_id=?", Long.class, other);
        db.update("UPDATE audit_events SET request_id=? WHERE id=?", requestId, otherEventId);

        MockHttpServletResponse first = mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long eventId = mapper.readTree(first.getContentAsByteArray()).get("id").asLong();
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(eventId));

        Map<String, Object> changedBody = Map.of("requestId", requestId, "type", SCORE_CHANGE_EVENT, "objectType", COURSE_OBJECT_TYPE,
                "objectId", AUDITED_COURSE_ID, "target", ALTERED_AUDIT_TARGET, "before", COURSE_BEFORE, "after", COURSE_AFTER);
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(changedBody)))
                .andExpect(status().isConflict());
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, otherKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                course, requestId)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                other, requestId)).isEqualTo(1);
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).param("target", AUDITED_COURSE_TARGET))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value(SCORE_CHANGE_EVENT));
        sealer.sealNow();
        Long sequence = db.queryForObject("SELECT seal_seq FROM audit_events WHERE id=?", Long.class, eventId);
        assertThat(sealer.verify(sequence, AUDIT_CHAIN_VERIFICATION_LIMIT).get("ok")).isEqualTo(true);
    }

    @Autowired private com.melonhub.rbac.service.port.governance.GovernanceUseCase governance;

    @Test
    void departmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplications() throws Exception {
        long d2 = r.department(new Requests.Department(TRANSFER_DEPARTMENT_NAME, TRANSFER_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        String username = TRANSFER_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(EMPLOYEE, username, EMPTY_TEXT, List.of(d1)), PASSWORD, ACTOR);
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String grantId = mapper.readTree(send(put(grantPath(role)), Map.of()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("grantId").asText();
        String bearer = BEARER_PREFIX + mapper.readTree(mvc.perform(post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(FIRST_APP_PREFIX + suffix, SECOND_APP_PREFIX + suffix)))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        for (List<Long> memberships : List.of(List.of(d2), List.of(d1, d2), List.<Long>of())) {
            r.user(new Requests.User(EMPLOYEE, username, EMPTY_TEXT, memberships), user, ACTOR);
            persistence.flush();
            persistence.clear();
            send(get(grantsPath()), null)
                    .andExpect(jsonPath("$[0].grantId").value(grantId)).andExpect(jsonPath("$.length()").value(1));
            for (long app : List.of(a1, a2)) {
                send(get(effectivePath(app)), null).andExpect(status().isOk()).andExpect(jsonPath("$.loginAllowed").value(true));
            }
            mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, bearer).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                    .andExpect(status().isOk());
        }
        send(delete(ADMIN_USERS + "/" + user + SESSIONS), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.revoked").value(1));
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, bearer).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                .andExpect(status().isUnauthorized());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }

    @Test
    void emptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannot() throws Exception {
        long dept = r.department(new Requests.Department(REMOVABLE_DEPARTMENT_NAME, REMOVABLE_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        r.user(new Requests.User(EMPLOYEE, GLOBAL_USER_PREFIX + suffix, EMPTY_TEXT, List.of(dept)), user, ACTOR);
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(delete(ADMIN_DEPARTMENTS + "/" + dept), null).andExpect(status().isConflict());
        r.user(new Requests.User(EMPLOYEE, GLOBAL_USER_PREFIX + suffix, EMPTY_TEXT, List.of()), user, ACTOR);
        send(delete(ADMIN_DEPARTMENTS + "/" + dept), null).andExpect(status().is2xxSuccessful());
        send(delete(ADMIN_APPLICATIONS + "/" + a1), null).andExpect(status().isConflict());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }

    @Test
    void noDepartmentAuthorizationStorageOrRoutesRemain() throws Exception {
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()
                AND table_name IN ('roles','permissions','role_inheritances','permission_contexts','context_roles',
                'user_roles','role_permissions','access_requests','access_reviews','access_review_items',
                'permission_merge_archive','permission_migration_archive','role_migration_archive')
                """, Integer.class)).isZero();
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
                AND table_name='users' AND column_name IN ('active_department_id','context_version')
                """, Integer.class)).isZero();
        for (String path : OBSOLETE_ADMIN_ROUTES) {
            send(get(ADMIN + path), null).andExpect(status().isNotFound());
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_functions WHERE code LIKE 'domain.%'", Integer.class)).isZero();
    }

    @Test
    void renameAndDisableInvalidateExistingSessionsWithoutRemovingGrants() throws Exception {
        String username = RENAMED_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(RENAMED_EMPLOYEE_NAME, username, EMPTY_TEXT, List.of(d1)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long teacher = role(Set.of(login), Set.of());
        send(put(grantPath(teacher)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        r.user(new Requests.User(UPDATED_EMPLOYEE_NAME, username, EMPTY_TEXT, List.of(d1)), user, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());
        r.user(new Requests.User(UPDATED_EMPLOYEE_NAME, username + UPDATED_USERNAME_SUFFIX, EMPTY_TEXT, List.of(d1)), user, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isUnauthorized());
        String next = courseToken(username + UPDATED_USERNAME_SUFFIX);
        r.userStatus(user, false, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, next)).andExpect(status().isUnauthorized());
        r.userStatus(user, true, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, next)).andExpect(status().isUnauthorized());
        String fresh = courseToken(username + UPDATED_USERNAME_SUFFIX);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, fresh)).andExpect(status().isOk());
    }

    @Test
    void retiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembership() throws Exception {
        long id = role(Set.of(loginOne, loginTwo), Set.of());
        long rule = constraint(USER_ROLE_SCOPE, CARDINALITY, Map.of("maximum", APPLICATION_BLOCKED_MAXIMUM));
        send(put(grantPath(id)), Map.of()).andExpect(status().isConflict());
        send(put(CONSTRAINTS + "/" + rule), Map.of("scope", USER_ROLE_SCOPE, "type", CARDINALITY,
                "enabled", true, "params", Map.of("maximum", SINGLE_ASSIGNMENT_MAXIMUM))).andExpect(status().isOk());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(true));
        }
        send(delete(grantPath(id)), null).andExpect(status().isNoContent());
        send(delete(ROLES + "/" + id), null).andExpect(status().isNoContent());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        }
        send(get(grantsPath()), null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void catalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperation() throws Exception {
        String catalog = catalogPath(a1);
        long id = responseId(send(post(catalog), READ_ORDER).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        String resource = catalog + "/" + id;
        send(put(resource), UPDATED_READ_ORDER)
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(UPDATED_READ_ORDER.name()));
        long permission = permission(a1, pageOne, READ_ORDER_BUTTON, PermissionKind.BUTTON);
        send(put(resource + PERMISSION_RESOURCES), new PermissionMapping(Set.of(permission))).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isConflict());
        send(put(resource + PERMISSION_RESOURCES), new PermissionMapping(Set.of())).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isNoContent());
        send(delete(permissionPath(a1) + "/" + permission), null).andExpect(status().isNoContent());
        send(get(catalog), null).andExpect(jsonPath("$").isEmpty());
        send(get(permissionPath(a1)), null).andExpect(jsonPath("$[?(@.code == 'orders:read')]").isEmpty());
    }

    @Test
    void inheritedPermissionsCannotBypassExclusionAndParentEditsCheckDescendants() throws Exception {
        long issuer = role(Set.of(buttonOne), Set.of());
        long reader = role(Set.of(), Set.of(issuer));
        long reviewer = role(Set.of(loginTwo), Set.of());
        role(Set.of(buttonOne), Set.of(reviewer));
        long rule = constraint(ROLE_PERMISSION_SCOPE, MUTUAL_EXCLUSION,
                Map.of("leftPermissionId", buttonOne, "rightPermissionId", loginTwo));
        send(post(ROLES), new RoleInput(CONFLICTING_CHILD_CODE, CONFLICTING_CHILD_NAME, EMPTY_TEXT, true, Set.of(reader), Set.of(loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(get(CONSTRAINT_STATUS).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(ROLES + "/" + issuer), new RoleInput(EDITED_ISSUER_CODE, EDITED_ISSUER_NAME, EMPTY_TEXT, true,
                Set.of(), Set.of(buttonOne, loginTwo))).andExpect(status().isConflict());
    }

    @Test
    void editingAncestorChecksEveryExistingChildBeforeWriting() throws Exception {
        long parent = role(Set.of(pageOne), Set.of());
        long middle = role(Set.of(), Set.of(parent));
        long child = role(Set.of(buttonOne), Set.of(middle));
        constraint(ROLE_PERMISSION_SCOPE, MUTUAL_EXCLUSION,
                Map.of("leftPermissionId", buttonOne, "rightPermissionId", loginTwo));
        send(put(ROLES + "/" + parent), new RoleInput(PARENT_ROLE_CODE, ANCESTOR_ROLE_NAME, EMPTY_TEXT, true, Set.of(), Set.of(loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(child)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
    }

    @Test
    void inheritedRolesCannotBypassMutualExclusionOrStatus() throws Exception {
        long left = role(Set.of(loginOne), Set.of());
        long right = role(Set.of(loginTwo), Set.of());
        long child = role(Set.of(), Set.of(left));
        long third = role(Set.of(), Set.of());
        send(put(grantPath(child)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(third)), Map.of()).andExpect(status().isOk());
        constraint(USER_ROLE_SCOPE, MUTUAL_EXCLUSION, Map.of("leftRoleId", left, "rightRoleId", right));
        send(put(grantPath(right)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(put(ROLES + "/" + third), new RoleInput(INHERITING_ROLE_CODE, INHERITING_ROLE_NAME, EMPTY_TEXT, true, Set.of(right), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        constraint(USER_ROLE_SCOPE, CARDINALITY, Map.of("maximum", INHERITANCE_LIMIT));
        send(get(CONSTRAINT_STATUS).param("userId", Long.toString(user)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].code").value(CARDINALITY_CONFLICT));
    }

    @Test
    void inheritedCompanionCountsOnceAcrossDiamondWithoutAutomaticMenuAncestors() throws Exception {
        long parent = role(Set.of(pageOne), Set.of());
        long left = role(Set.of(), Set.of(parent));
        long right = role(Set.of(), Set.of(parent));
        constraint(ROLE_PERMISSION_SCOPE, CO_OCCURRENCE, Map.of("requiredPermissionId", buttonOne, "companionPermissionId", pageOne));
        constraint(ROLE_PERMISSION_SCOPE, CARDINALITY, Map.of("applicationId", a1, "maximum", INHERITANCE_LIMIT));
        long child = role(Set.of(buttonOne), Set.of(left, right));
        send(get(CONSTRAINT_STATUS).param("roleId", Long.toString(child)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
        send(put(ROLES + "/" + parent), new RoleInput(PARENT_ROLE_CODE, DIAMOND_PARENT_NAME, EMPTY_TEXT, true, Set.of(), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(CO_OCCURRENCE_CONFLICT));
    }
}
