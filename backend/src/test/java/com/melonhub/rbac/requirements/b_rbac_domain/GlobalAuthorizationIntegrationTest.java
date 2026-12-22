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
    private static final String AUTHORIZATION = "/api/admin/authorization";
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
        user = r.user(new Requests.User("员工", "global-user-" + suffix, "", List.of()), null, "test");
        loginOne = permission(a1, null, "login", PermissionKind.LOGIN);
        loginTwo = permission(a2, null, "login", PermissionKind.LOGIN);
        pageOne = permission(a1, loginOne, "orders", PermissionKind.PAGE);
        buttonOne = permission(a1, pageOne, "orders:approve", PermissionKind.BUTTON);
    }

    @Test
    void oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());

        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.grantId").isNotEmpty());
        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(true))
                .andExpect(jsonPath("$.direct[0].code").value("orders:approve"))
                .andExpect(jsonPath("$.inherited[0].code").value("login"))
                .andExpect(jsonPath("$.inherited[1].code").value("orders"));
        send(get(effectivePath(a2)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(true))
                .andExpect(jsonPath("$.direct.length()").value(1))
                .andExpect(jsonPath("$.direct[0].code").value("login"))
                .andExpect(jsonPath("$.inherited").isEmpty());

        send(delete(grantPath(role)), null).andExpect(status().isNoContent());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
    }

    @Test
    void globalGrantChangesQueueUserEventsOnlyForAffectedApplications() throws Exception {
        long unrelated = ((Number) r.application(new Requests.Application("其他应用", "s3-" + suffix, ""), "test")
                .get("id")).longValue();
        long parent = role(Set.of(loginTwo), Set.of());
        long child = role(Set.of(buttonOne), Set.of(parent));
        long firstHook = roleChangeHook(a1);
        long secondHook = roleChangeHook(a2);
        long unrelatedHook = roleChangeHook(unrelated);
        String externalId = "global-user-" + suffix;

        send(put(grantPath(child)), Map.of()).andExpect(status().isOk());
        send(delete(grantPath(child)), null).andExpect(status().isNoContent());
        String roleCode = db.queryForObject("SELECT code FROM global_roles WHERE id=?", String.class, child);
        Map<String, List<Map<String, String>>> batch = Map.of("grants", List.of(Map.of("externalId", externalId, "roleCode", roleCode)));
        send(post(AUTHORIZATION + "/role-grants/import"), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1));
        send(post(AUTHORIZATION + "/role-grants/import"), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.unchanged").value(1));

        assertUserEvents(firstHook, a1, child, externalId);
        assertUserEvents(secondHook, a2, child, externalId);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM webhook_deliveries WHERE webhook_id=?", Long.class, unrelatedHook))
                .isZero();
    }

    private long roleChangeHook(long applicationId) {
        return ((Number) webhooks.create(applicationId, new Requests.Webhook("角色分配变更", "http://127.0.0.1:1/hook",
                null, List.of("user.roles.changed"), true), "test").get("id")).longValue();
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
        long submenu = permission(a1, pageOne, "orders:details", PermissionKind.PAGE);
        send(put(permissionPath(a1) + "/" + pageOne), input(submenu, "orders", PermissionKind.PAGE, true))
                .andExpect(status().isConflict());
        send(put(permissionPath(a1) + "/" + pageOne), input(loginTwo, "orders", PermissionKind.PAGE, true))
                .andExpect(status().isBadRequest());
        send(delete(permissionPath(a1) + "/" + pageOne), null).andExpect(status().isConflict());

        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk());
        send(put(permissionPath(a1) + "/" + pageOne), input(loginOne, "orders", PermissionKind.PAGE, false))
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
        current.grant("test", java.time.Instant.now().minusSeconds(1));
        persistence.flush();
        persistence.clear();

        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(false));
        assertThat(governance.expireAssignments(50)).isPositive();
        assertThat(governance.expireAssignments(50)).isZero();
        send(get(AUTHORIZATION + "/users/" + user + "/roles"), null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void scopedManagersAndApplicationKeysCannotWriteGlobalRoles() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        String key = (String) r.createKey(a1, new Requests.ApiKey("验证应用密钥", null), "test").get("apiKey");
        RoleInput body = new RoleInput("scoped", "尝试越界修改", "", true, Set.of(), Set.of(buttonOne));
        mvc.perform(put(AUTHORIZATION + "/roles/" + role).header("Authorization", scoped)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key)).andExpect(status().isOk());
        mvc.perform(put(AUTHORIZATION + "/roles/" + role).header("X-API-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json(body))).andExpect(status().isUnauthorized());
    }

    @Test
    void aPlatformOperatorWithGeneralRoleFunctionsCannotDelegateConsoleAdministration() throws Exception {
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long manageAccounts = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "user.credentials");
        long parent = role(Set.of(manageAccounts), Set.of());
        long inherited = role(Set.of(buttonOne), Set.of(parent));
        String limitedOperator = login(account(AdminPrincipal.ADMIN, null));
        RoleInput mutation = new RoleInput("attempt-" + suffix, "控制台管理角色", "", true, Set.of(parent), Set.of(buttonOne));
        mvc.perform(post(AUTHORIZATION + "/roles").header("Authorization", limitedOperator)
                .contentType(MediaType.APPLICATION_JSON).content(json(mutation))).andExpect(status().isForbidden());
        mvc.perform(put(grantPath(inherited)).header("Authorization", limitedOperator)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        send(get(AUTHORIZATION + "/users/" + user + "/roles"), null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void globalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignments() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String request = "/api/v1/global-access-requests";
        String governance = AUTHORIZATION + "/governance";
        String firstKey = (String) r.createKey(a1, new Requests.ApiKey("角色申请调用方", null), "test").get("apiKey");
        String caller = "global-user-" + suffix;
        long requestId = responseId(mvc.perform(post(request).header("X-API-Key", firstKey)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("externalId", caller,
                        "roleId", role, "reason", "跨应用岗位申请", "durationDays", 30))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        send(get(governance).param("status", "PENDING"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].applicationIds.length()").value(2));
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        mvc.perform(get(governance).header("Authorization", scoped).param("status", "PENDING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        String decision = governance + "/" + requestId + "/decision";
        Map<String, Object> approval = Map.of("decision", "APPROVE", "applicationIds", List.of(a1, a2));
        mvc.perform(post(decision).header("Authorization", scoped).contentType(MediaType.APPLICATION_JSON).content(json(approval)))
                .andExpect(status().isForbidden());
        send(post(decision), Map.of("decision", "APPROVE", "applicationIds", List.of(a1))).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(post(decision), approval).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.grantId").isNotEmpty()).andExpect(jsonPath("$.expiresAt").isNotEmpty());
        send(post(decision), approval).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        Map<String, Object> review = Map.of("userId", user, "roleId", role, "reason", "复核原始授予");
        long oldReviewId = responseId(send(post(governance + "/reviews"), review).andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationIds.length()").value(2)).andReturn().getResponse().getContentAsByteArray());
        String oldReview = governance + "/" + oldReviewId + "/decision";
        Map<String, Object> revoke = Map.of("decision", "REVOKE", "applicationIds", List.of(a1, a2));
        mvc.perform(post(oldReview).header("Authorization", scoped).contentType(MediaType.APPLICATION_JSON).content(json(revoke)))
                .andExpect(status().isForbidden());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(post(oldReview), revoke).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SKIPPED"));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        long currentReviewId = responseId(send(post(governance + "/reviews"), review).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        send(post(governance + "/" + currentReviewId + "/decision"), revoke).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));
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
        OperationInput read = new OperationInput("approve-order", "通过订单", Method.POST, "/orders/{id}/approve", true);
        String catalogPath = AUTHORIZATION + "/applications/" + a1 + "/api-catalog";
        send(get(effectivePath(a1).replace("/permissions", "/api-decision")).param("operation", read.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));

        MockHttpServletResponse response = send(post(catalogPath), read).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
        send(put(catalogPath + "/" + operation + "/permissions"), new PermissionMapping(Set.of(loginTwo)))
                .andExpect(status().isBadRequest());
        send(put(catalogPath + "/" + operation + "/permissions"), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        send(get(effectivePath(a1).replace("/permissions", "/api-decision")).param("operation", read.code()), null)
                .andExpect(jsonPath("$.allowed").value(true));

        OperationInput missing = new OperationInput("other", "另一个 API", Method.GET, "/orders", true);
        OperationInput updated = new OperationInput(read.code(), "批准订单", Method.POST, read.route(), false);
        ImportInput batch = new ImportInput(1, List.of(updated, missing));
        send(post(catalogPath + "/preview"), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].change").value("UPDATE")).andExpect(jsonPath("$[1].change").value("CREATE"));
        send(post(catalogPath + "/import"), batch).andExpect(status().isOk());
        send(post(catalogPath + "/preview"), batch).andExpect(jsonPath("$[0].change").value("UNCHANGED"))
                .andExpect(jsonPath("$[1].change").value("UNCHANGED"));
        send(get(catalogPath), null).andExpect(jsonPath("$[0].permissionIds[0]").value(buttonOne))
                .andExpect(jsonPath("$[1].code").value("other"));
        send(get(effectivePath(a1).replace("/permissions", "/api-decision")).param("operation", read.code()), null)
                .andExpect(jsonPath("$.allowed").value(false));
        send(delete(catalogPath + "/" + operation), null).andExpect(status().isConflict());
    }

    @Test
    void signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses() throws Exception {
        String firstAppCode = "s1-" + suffix;
        String secondAppCode = "s2-" + suffix;
        String username = "shared-identity-" + suffix;
        user = identity.provisionUser(new Requests.User("统一身份", username, "", List.of()), PASSWORD, "test");
        long assignment = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        MockHttpServletRequestBuilder login = post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(firstAppCode, secondAppCode))));
        mvc.perform(login).andExpect(status().isForbidden());
        long second = role(Set.of(loginTwo), Set.of());
        send(put(grantPath(second)), Map.of()).andExpect(status().isOk());
        MockHttpServletResponse reply = mvc.perform(login).andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(reply.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/auth/me").header("Authorization", token))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", firstAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions[0]").value("orders"))
                .andExpect(jsonPath("$.permissions[1]").value("orders:approve"));
        mvc.perform(get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", secondAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions").isEmpty());
        mvc.perform(get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", "melonhub-console"))
                .andExpect(status().isUnauthorized());

        String catalog = AUTHORIZATION + "/applications/" + a1 + "/api-catalog";
        MockHttpServletResponse op = send(post(catalog), new OperationInput("approveOrder", "审批", Method.POST, "/orders/{id}", true, "OA"))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(op.getContentAsByteArray()).get("id").asLong();
        MockHttpServletRequestBuilder single = get("/auth/api-permissions/OA").header("Authorization", token).header("X-MelonHub-Application", firstAppCode);
        MockHttpServletRequestBuilder list = get("/auth/api-permissions").header("Authorization", token).header("X-MelonHub-Application", firstAppCode);
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        send(put(catalog + "/" + operation + "/permissions"), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value("OA"));
        send(put(catalog + "/" + operation + "/permissions"), new PermissionMapping(Set.of()))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        String applicationStatus = "/api/admin/applications/" + a2 + "/status";
        MockHttpServletRequestBuilder secondAudience = get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", secondAppCode);
        send(patch(applicationStatus), new Requests.Enabled(false)).andExpect(status().isOk());
        mvc.perform(login).andExpect(status().isForbidden());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        send(patch(applicationStatus), new Requests.Enabled(true)).andExpect(status().isOk());
        mvc.perform(secondAudience).andExpect(status().isOk());
        send(delete(grantPath(second)), null).andExpect(status().isNoContent());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        mvc.perform(post("/auth/logout").header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(list).andExpect(status().isUnauthorized());
    }

    @Test
    void consoleSignsInAsUnifiedUserAndChecksItsApplicationPermissionForEveryRequest() throws Exception {
        String username = "unified-console-" + suffix;
        user = identity.provisionUser(new Requests.User("统一用户", username, "", List.of()), PASSWORD, "test");
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        long login = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "console.login");
        long view = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "authorization.view");
        Map<String, String> loginBody = java.util.Map.of("username", username, "password", PASSWORD);
        send(post("/api/auth/console/login"), loginBody).andExpect(status().isForbidden());

        long loginRole = role(Set.of(login), Set.of());
        send(put(grantPath(loginRole)), java.util.Map.of()).andExpect(status().isOk());
        MockHttpServletResponse response = send(post("/api/auth/console/login"), loginBody).andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(user)).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/api/auth/console/me").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user));
        mvc.perform(get("/api/auth/console/permissions").header("Authorization", token)).andExpect(status().isForbidden());

        long viewRole = role(Set.of(view), Set.of());
        send(put(grantPath(viewRole)), java.util.Map.of()).andExpect(status().isOk());
        mvc.perform(get("/api/auth/console/permissions").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        mvc.perform(get(AUTHORIZATION + "/roles").header("Authorization", token)).andExpect(status().isForbidden());
        db.update("INSERT INTO console_operator_scopes (user_id, scope_kind) VALUES (?, 'PLATFORM')", user);
        mvc.perform(get(AUTHORIZATION + "/roles").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post(AUTHORIZATION + "/roles").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(new RoleInput("blocked-" + suffix, "禁止", "", true, Set.of(), Set.of()))))
                .andExpect(status().isForbidden());
        long configure = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "authorization.configure");
        long configureRole = role(Set.of(configure), Set.of());
        send(put(grantPath(configureRole)), Map.of()).andExpect(status().isOk());
        mvc.perform(post(AUTHORIZATION + "/roles").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(new RoleInput("created-" + suffix, "统一身份写入", "", true, Set.of(), Set.of()))))
                .andExpect(status().isCreated());

        long roleManage = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "role.manage");
        long scopeRole = role(Set.of(roleManage), Set.of());
        send(put(grantPath(scopeRole)), Map.of()).andExpect(status().isOk());
        long scopedUser = identity.provisionUser(new Requests.User("部门管理员", "scoped-console-" + suffix, "", List.of()), PASSWORD, "test");
        mvc.perform(put(AUTHORIZATION + "/console-operators/" + scopedUser + "/scope")
                        .header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "DEPARTMENT", "targetId", d1))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/console/me").header("Authorization", token)).andExpect(status().isOk());

        send(delete(grantPath(viewRole)), null).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/console/permissions").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/console/logout").header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/console/me").header("Authorization", token)).andExpect(status().isUnauthorized());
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
        String base = AUTHORIZATION + "/applications/" + app;
        var catalog = mapper.readTree(send(get(base + "/api-catalog"), null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(catalog.size()).isGreaterThan(60);
        boolean foundImport = false, foundView = false, foundDecision = false;
        for (var operation : catalog) {
            String path = operation.get("route").asText();
            var ids = operation.get("permissionIds");
            if (path.endsWith("/role-grants/import")) {
                foundImport = true;
                assertThat(operation.get("allRequired").asBoolean()).isTrue();
                assertThat(Set.of(ids.get(0).asLong(), ids.get(1).asLong()))
                        .containsExactlyInAnyOrder(consolePermission("authorization.import"), consolePermission("authorization.assign"));
            } else if (path.equals(AUTHORIZATION + "/applications")) {
                foundView = true;
                assertThat(ids.get(0).asLong()).isEqualTo(consolePermission("authorization.view"));
            } else if (path.contains("governance") && ids.size() == 2) {
                foundDecision = true;
                assertThat(operation.get("allRequired").asBoolean()).isFalse();
            }
        }
        assertThat(foundImport && foundView && foundDecision).isTrue();
        assertThat(db.queryForObject("SELECT kind FROM application_permissions WHERE id=?", String.class,
                consolePermission("org.view"))).isEqualTo("MENU");
        assertThat(db.queryForObject("SELECT parent_id FROM application_permissions WHERE id=?", Long.class,
                consolePermission("user.status"))).isEqualTo(consolePermission("console.users"));
        send(post(base + "/api-catalog"), new OperationInput("demo", "示例", Method.GET, "/demo", true))
                .andExpect(status().isConflict());
        send(delete(base + "/permissions/" + consolePermission("user.status")), null).andExpect(status().isConflict());
        send(patch("/api/admin/applications/" + app + "/status"), new Requests.Enabled(false)).andExpect(status().isConflict());
        send(put("/api/admin/applications/" + app), new Requests.Application("平台", "renamed", ""))
                .andExpect(status().isConflict());
    }

    @Test
    void authorizationReaderCanSelectOnlyItsApplicationWithoutOrganizationRead() throws Exception {
        String username = "reader-" + suffix;
        user = identity.provisionUser(new Requests.User("授权查看", username, "", List.of()), PASSWORD, "test");
        long roleId = role(Set.of(consolePermission("authorization.view"), consolePermission("user.status")), Set.of());
        send(put(grantPath(roleId)), Map.of()).andExpect(status().isOk());
        send(put(AUTHORIZATION + "/console-operators/" + user + "/scope"), Map.of("kind", "APPLICATION", "targetId", a1))
                .andExpect(status().isNoContent());
        var response = send(post("/api/auth/console/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get(AUTHORIZATION + "/applications").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(a1)).andExpect(jsonPath("$[0].owner").doesNotExist())
                .andExpect(jsonPath("$[0].activeKeyCount").doesNotExist());
        mvc.perform(get("/api/admin/applications").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get(AUTHORIZATION + "/applications/" + a2 + "/permissions").header("Authorization", token))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/admin/users/" + user + "/status").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json(new Requests.Enabled(false)))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/users/" + user + "/sessions").header("Authorization", token))
                .andExpect(status().isForbidden());
    }

    @Test
    void unifiedApplicationAdministratorManagesOnlyItsAssignedApplication() throws Exception {
        String username = "验收软件.admin";
        user = identity.provisionUser(new Requests.User("软件管理员", username, "", List.of()), PASSWORD, "test");
        long applicationManage = db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code='application.manage'
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        long roleId = role(Set.of(applicationManage, consolePermission("org.view")), Set.of());
        send(put(grantPath(roleId)), Map.of()).andExpect(status().isOk());
        send(put(AUTHORIZATION + "/console-operators/" + user + "/scope"), Map.of("kind", "APPLICATION", "targetId", a1))
                .andExpect(status().isNoContent());
        MockHttpServletResponse response = send(post("/api/auth/console/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        mvc.perform(get("/api/admin/users").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/admin/departments").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        String applications = "/api/admin/applications";
        com.melonhub.rbac.dto.Requests.Application allowed = new Requests.Application("已更新的软件", "s1-" + suffix, "");
        com.melonhub.rbac.dto.Requests.Application other = new Requests.Application("越界的名称", "s2-" + suffix, "");
        com.melonhub.rbac.dto.Requests.Application additional = new Requests.Application("新增软件", "scope-test-" + suffix, "");
        mvc.perform(put(applications + "/" + a1).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(allowed)))
                .andExpect(status().isOk());
        mvc.perform(put(applications + "/" + a2).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(other)))
                .andExpect(status().isForbidden());
        mvc.perform(patch(applications + "/" + a2 + "/status").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(new Requests.Enabled(false))))
                .andExpect(status().isForbidden());
        mvc.perform(delete(applications + "/" + a2).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(post(applications).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(additional)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a1)).isEqualTo(allowed.name());
        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a2)).isEqualTo("SecTwo");
        assertThat(db.queryForObject("SELECT enabled FROM applications WHERE id=?", Boolean.class, a2)).isTrue();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM applications WHERE code=?", Long.class, additional.code())).isZero();
    }

    @Test
    void courseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNames() throws Exception {
        String username = "course-contract-" + suffix;
        user = identity.provisionUser(new Requests.User("课程契约用户", username, "", List.of()), PASSWORD, "test");
        long course = ((Number) r.application(new Requests.Application("课程系统", "course-project-management", ""), "test")
                .get("id")).longValue();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long uiMenu = permission(course, login, "MCO", PermissionKind.MENU);
        long authority = permission(course, login, "TC", PermissionKind.PAGE);
        String catalogPath = AUTHORIZATION + "/applications/" + course + "/api-catalog";
        MockHttpServletResponse operationResponse = send(post(catalogPath), new OperationInput("createTerm", "新增学期",
                Method.POST, "/terms", true, "TC")).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(operationResponse.getContentAsByteArray()).get("id").asLong();
        String mappingPath = catalogPath + "/" + operation + "/permissions";
        send(put(mappingPath), new PermissionMapping(Set.of(authority))).andExpect(status().isOk());
        long adminRole = db.queryForObject("SELECT id FROM global_roles WHERE code='course.admin'", Long.class);
        RoleInput role = new RoleInput("course.admin", "课程系统管理员", "测试角色", true, Set.of(), Set.of(login, uiMenu, authority));
        send(put(AUTHORIZATION + "/roles/" + adminRole), role).andExpect(status().isOk());
        send(put(grantPath(adminRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder loginRequest = post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("course-project-management"))));
        MockHttpServletResponse response = mvc.perform(loginRequest).andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        MockHttpServletResponse identityResponse = mvc.perform(get("/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse();
        Map<String, Object> identityBody = mapper.readValue(identityResponse.getContentAsByteArray(),
                new com.fasterxml.jackson.core.type.TypeReference<>() { });
        assertThat(identityBody.get("roles")).isEqualTo(List.of("course.admin"));
        assertThat(identityBody.get("permissions")).isEqualTo(List.of("MCO"));
        mvc.perform(get("/auth/api-permissions").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value("TC"));
        mvc.perform(get("/auth/api-permissions/TC").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get("/auth/api-permissions/MCO").header("Authorization", token))
                .andExpect(status().isNotFound());
        send(put(mappingPath), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get("/auth/api-permissions").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        mvc.perform(get("/auth/api-permissions/TC").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    }

    @Test
    void courseDirectoryUsesGlobalPermissions() throws Exception {
        String username = "global-org-" + suffix;
        long department = r.department(new Requests.Department("联调组织", "global-org-" + suffix), null, "test");
        user = identity.provisionUser(new Requests.User("目录验收", username, "", List.of(department)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long directory = permission(course, login, "ORG_VIEW", PermissionKind.PAGE);
        long courseMenu = permission(course, login, "MCO", PermissionKind.MENU);
        long loginRole = role(Set.of(courseMenu), Set.of());
        long directoryRole = role(Set.of(directory), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String members = "/auth/departments/" + department + "/users";
        MockHttpServletRequestBuilder menu = get("/auth/permissions/MCO").header("Authorization", token);

        mvc.perform(get("/auth/departments").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        send(put(grantPath(directoryRole)), Map.of()).andExpect(status().isOk());
        mvc.perform(get("/auth/departments").header("Authorization", token).param("keyword", "global-org-" + suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(department));
        mvc.perform(get(members).header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(username));
        mvc.perform(get("/auth/departments/" + d1 + "/users").header("Authorization", token).param("keyword", username))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(members).header("Authorization", token).header("X-MelonHub-Application", "s1-" + suffix))
                .andExpect(status().isUnauthorized());
        send(delete(grantPath(directoryRole)), null).andExpect(status().isNoContent());
        mvc.perform(get(members).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
    }

    @Test
    void courseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScope() throws Exception {
        String username = "global-audit-" + suffix;
        long department = r.department(new Requests.Department("授权审计部门", "audit-scope-" + suffix), null, "test");
        user = identity.provisionUser(new Requests.User("审计验收", username, "", List.of(department, d1)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long audit = permission(course, login, "AV", PermissionKind.PAGE);
        long loginRole = role(Set.of(login), Set.of());
        long auditRole = role(Set.of(audit), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(auditRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String auditPath = "/auth/audit-logs";
        String scope = AUTHORIZATION + "/users/" + user + "/applications/" + course + "/audit-scope";
        String catalogPath = AUTHORIZATION + "/applications/" + course + "/api-catalog";
        long operation = responseId(send(post(catalogPath),
                new OperationInput("queryAuditLogs", "查审计", Method.GET, "/audit-logs", true, "AV"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        String mapping = catalogPath + "/" + operation + "/permissions";
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        r.audit(username, "score_changed", "其他部门", d1, course);
        r.audit(username, "score_changed", "其他应用", department, a1);
        r.audit(username, "USER_ROLES_UPDATED", "普通平台审计", department, course);
        String key = (String) r.createKey(course, new Requests.ApiKey("审计写入", null), "test").get("apiKey");
        Map<String, Object> event = Map.of("requestId", java.util.UUID.randomUUID().toString(),
                "type", "score_changed", "objectType", "class", "objectId", "cpm-class-42", "target", "本部门",
                "departmentId", department, "before", Map.of("note", "text; after=still inside", "score", 70),
                "after", Map.of("courseId", "cpm-course-5", "score", 85));
        mvc.perform(post(auditPath).header("Authorization", token).header("X-API-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json(event)))
                .andExpect(status().isCreated());
        HashMap<String, Object> changedDepartment = new java.util.HashMap<>(event);
        changedDepartment.put("departmentId", d1);
        mvc.perform(post(auditPath).header("Authorization", token).header("X-API-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json(changedDepartment))).andExpect(status().isConflict());
        mvc.perform(get(auditPath).header("Authorization", token)).andExpect(status().isForbidden());

        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(course)));
        mvc.perform(put(scope).header("Authorization", scoped).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("departmentIds", List.of(department))))).andExpect(status().isForbidden());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        send(get(scope), null).andExpect(status().isOk()).andExpect(jsonPath("$.departmentIds[0]").value(department));
        mvc.perform(get(auditPath).header("Authorization", token).param("actorId", Long.toString(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].target").value("本部门"))
                .andExpect(jsonPath("$.items[0].before.note").value("text; after=still inside"))
                .andExpect(jsonPath("$.items[0].after.score").value(85))
                .andExpect(jsonPath("$.items[0].courseId").value("cpm-course-5"))
                .andExpect(jsonPath("$.items[0].classId").value("cpm-class-42"));
        send(put(mapping), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get(auditPath).header("Authorization", token)).andExpect(status().isForbidden());
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of())).andExpect(status().isNoContent());
        mvc.perform(get(auditPath).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk());
    }

    private long courseApplication() {
        return ((Number) r.application(new Requests.Application("课程系统", "course-project-management", ""), "test")
                .get("id")).longValue();
    }

    private String courseToken(String username) throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("course-project-management")))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
    }

    @Test
    void unifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredential() throws Exception {
        String username = "shared-password-" + suffix;
        String nextPassword = "New-Test-Only-Passw0rd-2026";
        user = identity.provisionUser(new Requests.User("统一凭据", username, "", List.of()), PASSWORD, "test");
        long firstRole = role(Set.of(this.loginOne), Set.of());
        long secondRole = role(Set.of(this.loginTwo), Set.of());
        send(put(grantPath(firstRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(secondRole)), Map.of()).andExpect(status().isOk());

        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long consoleLogin = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "console.login");
        long consoleRole = role(Set.of(consoleLogin), Set.of());
        send(put(grantPath(consoleRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder appLogin = post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("s1-" + suffix, "s2-" + suffix))));
        String appToken = "Bearer " + mapper.readTree(mvc.perform(appLogin).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        MockHttpServletResponse consoleLoginResponse = send(post("/api/auth/console/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String consoleToken = "Bearer " + mapper.readTree(consoleLoginResponse.getContentAsByteArray()).get("accessToken").asText();

        mvc.perform(put("/api/auth/console/password").header("Authorization", consoleToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.PasswordChange(PASSWORD, nextPassword))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/auth/me").header("Authorization", appToken).header("X-MelonHub-Application", "s1-" + suffix))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/console/me").header("Authorization", consoleToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", nextPassword))))
                .andExpect(status().isOk());
    }

    @Test
    void unifiedConsoleTotpRequiresAndConsumesEachCodeOnceAcrossSessions() throws Exception {
        String username = "shared-mfa-" + suffix;
        user = identity.provisionUser(new Requests.User("统一两步验证", username, "", List.of()), PASSWORD, "test");
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long consoleLogin = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "console.login");
        long consoleRole = role(Set.of(consoleLogin), Set.of());
        send(put(grantPath(consoleRole)), Map.of()).andExpect(status().isOk());
        MockHttpServletResponse loggedIn = send(post("/api/auth/console/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String firstToken = "Bearer " + mapper.readTree(loggedIn.getContentAsByteArray()).get("accessToken").asText();

        MockHttpServletResponse setup = mvc.perform(post("/api/auth/console/mfa/setup").header("Authorization", firstToken))
                .andExpect(status().isOk()).andReturn().getResponse();
        String secret = mapper.readTree(setup.getContentAsByteArray()).get("secret").asText();
        long step = com.melonhub.rbac.security.Totp.currentStep();
        String code = com.melonhub.rbac.security.Totp.codeAt(secret, step);
        mvc.perform(post("/api/auth/console/mfa/confirm").header("Authorization", firstToken)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("code", code))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/console/me").header("Authorization", firstToken)).andExpect(status().isUnauthorized());

        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD, "mfaCode", code))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_INVALID"));
        long loginStep = com.melonhub.rbac.security.Totp.currentStep();
        db.update("UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?", loginStep - 2, user);
        String loginCode = com.melonhub.rbac.security.Totp.codeAt(secret, loginStep);
        MockHttpServletResponse secondLogin = mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD, "mfaCode", loginCode))))
                .andExpect(status().isOk()).andReturn().getResponse();
        String secondToken = "Bearer " + mapper.readTree(secondLogin.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD, "mfaCode", loginCode))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_INVALID"));
        mvc.perform(get("/api/auth/console/me").header("Authorization", secondToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaEnabled").value(true));

        long nextStep = com.melonhub.rbac.security.Totp.currentStep();
        db.update("UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?", nextStep - 2, user);
        String disableCode = com.melonhub.rbac.security.Totp.codeAt(secret, nextStep);
        mvc.perform(post("/api/auth/console/mfa/disable").header("Authorization", secondToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("password", PASSWORD, "code", disableCode))))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/console/me").header("Authorization", secondToken)).andExpect(status().isUnauthorized());
        MockHttpServletResponse finalLogin = mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse();
        String finalToken = "Bearer " + mapper.readTree(finalLogin.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/api/auth/console/me").header("Authorization", finalToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaEnabled").value(false));
    }

    private long permission(long app, Long parent, String code, PermissionKind kind) throws Exception {
        MockHttpServletResponse response = send(post(permissionPath(app)), input(parent, code, kind, true)).andExpect(status().isCreated())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    private long role(Set<Long> permissions, Set<Long> parents) throws Exception {
        RoleInput body = new RoleInput("role-" + java.util.UUID.randomUUID(), "岗位", "", true, parents, permissions);
        MockHttpServletResponse response = send(post(AUTHORIZATION + "/roles"), body).andExpect(status().isCreated()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    private org.springframework.test.web.servlet.ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", operator);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        return mvc.perform(request);
    }

    private PermissionInput input(Long parent, String code, PermissionKind kind, boolean enabled) {
        return new PermissionInput(parent, code, code, kind, null, 0, enabled);
    }

    private String permissionPath(long app) { return AUTHORIZATION + "/applications/" + app + "/permissions"; }
    private String grantPath(long role) { return AUTHORIZATION + "/users/" + user + "/roles/" + role; }
    private String effectivePath(long app) { return AUTHORIZATION + "/users/" + user + "/applications/" + app + "/permissions"; }

    @Autowired private jakarta.persistence.EntityManager persistence;

    @Test
    void signedUserIsEncryptedAndTamperingFailsClosed() throws Exception {
        String value = db.queryForObject("select name from users where id=?", String.class, user);
        org.assertj.core.api.Assertions.assertThat(value != null && value.startsWith("enc:")).isTrue();
        db.update("update users set email='changed' where id=?", user);
        persistence.clear();
        send(get("/api/admin/users"), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }

    @Test
    void removalOfSignedPermissionIsDetected() throws Exception {
        long id = role(Set.of(loginOne, buttonOne), Set.of());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        db.update("delete from global_role_permissions where role_id=? and permission_id=?", id, buttonOne);
        persistence.clear();
        send(get(effectivePath(a1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }

    @Test
    void changedExpiryCannotHideInvalidSignature() throws Exception {
        long role = role(Set.of(loginOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        db.update("update global_role_grants set expires_at=current_timestamp-interval 1 day where user_id=?", user);
        persistence.clear();
        send(get(effectivePath(a1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }

    private long constraint(String scope, String type, Map<String, Object> params) throws Exception {
        byte[] body = send(post(AUTHORIZATION + "/constraints"), Map.of("scope", scope, "type", type,
                "enabled", true, "params", params)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray();
        return mapper.readTree(body).get("id").asLong();
    }

    @Test
    void simultaneousCompanionsAndRemovalUseFinalSet() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        long rule = constraint("USER_ROLE", "CO_OCCURRENCE", Map.of("requiredRoleId", a, "companionRoleId", b));
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONSTRAINT_CO_OCCURRENCE"))
                .andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(AUTHORIZATION + "/users/" + user + "/roles"), Map.of("roleIds", List.of(a, b)))
                .andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isConflict());
        send(get(AUTHORIZATION + "/constraints/status").param("userId", Long.toString(user)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
        send(put(AUTHORIZATION + "/constraints/" + rule + "/enabled"), Map.of("enabled", false)).andExpect(status().isOk());
        send(delete(grantPath(b)), null).andExpect(status().isNoContent());
        send(delete(AUTHORIZATION + "/constraints/" + rule), null).andExpect(status().isOk());
    }

    @Test
    void rolePermissionConflictAndCompanionAreCheckedOnBothSides() throws Exception {
        constraint("ROLE_PERMISSION", "MUTUAL_EXCLUSION", Map.of("leftPermissionId", loginOne, "rightPermissionId", loginTwo));
        constraint("ROLE_PERMISSION", "CO_OCCURRENCE", Map.of("requiredPermissionId", buttonOne, "companionPermissionId", pageOne));
        send(post(AUTHORIZATION + "/roles"), new RoleInput("both", "both", "", true, Set.of(), Set.of(loginOne, loginTwo, buttonOne)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.violations.length()").value(2));
        role(Set.of(buttonOne, pageOne), Set.of());
    }

    @Test
    void perApplicationLimitAndInvalidBounds() throws Exception {
        long a = role(Set.of(loginOne), Set.of());
        long b = role(Set.of(loginTwo), Set.of());
        constraint("USER_ROLE", "CARDINALITY", Map.of("applicationId", a1, "maximum", 0));
        send(put(grantPath(b)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(a)), Map.of()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CARDINALITY"));
        send(post(AUTHORIZATION + "/constraints"), Map.of("scope", "USER_ROLE", "type", "CARDINALITY",
                "enabled", true, "params", Map.of("minimum", 2, "maximum", 1))).andExpect(status().isBadRequest());
    }

    @org.springframework.boot.test.context.TestConfiguration
    static class Extension {
        @org.springframework.context.annotation.Bean
        ConstraintChecker timeWindow() {
            return new ConstraintChecker() {
                public boolean supports(ConstraintType type) { return type.value().equals("TIME_WINDOW"); }
                public java.util.Optional<ConstraintViolation> validate(ConstraintDefinition d, ConstraintContext context) {
                    return java.util.Optional.of(new ConstraintViolation(d.id(), "CONSTRAINT_TIME_WINDOW", "不在允许时间内"));
                }
            };
        }
    }

    @Test
    void registeredCheckerNeedsNoTableOrEngineChange() throws Exception {
        long role = role(Set.of(loginOne), Set.of());
        constraint("USER_ROLE", "TIME_WINDOW", Map.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONSTRAINT_TIME_WINDOW"));
    }

    @Test
    void applicationStatusDetectsExistingViolationAndExcludesOtherApplications() throws Exception {
        long assignment = role(Set.of(loginOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        constraint("USER_ROLE","CARDINALITY",Map.of("applicationId",a1,"maximum",0));
        send(get(AUTHORIZATION + "/constraints/status").param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].code").value("CONSTRAINT_CARDINALITY"));
        send(get(AUTHORIZATION + "/constraints/status").param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false,true})
    void exclusionRejectsEitherOrderAndSimultaneousGrant(boolean reverse) throws Exception {
        long left = role(Set.of(loginOne),Set.of());
        long right = role(Set.of(loginTwo),Set.of());
        constraint("USER_ROLE","MUTUAL_EXCLUSION",Map.of("leftRoleId",left,"rightRoleId",right));
        send(put(AUTHORIZATION + "/users/" + user + "/roles"),Map.of("roleIds",List.of(left,right)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_MUTUAL_EXCLUSION"));
        send(put(grantPath(reverse ? right : left)),Map.of()).andExpect(status().isOk());
        send(put(grantPath(reverse ? left : right)),Map.of()).andExpect(status().isConflict());
    }

    @Test
    void cardinalityLowerAndUpperBoundsCoverBothRelationships() throws Exception {
        long first = role(Set.of(loginOne), Set.of());
        long other = role(Set.of(loginTwo), Set.of());
        constraint("USER_ROLE","CARDINALITY",Map.of("minimum",1,"maximum",1));
        send(put(grantPath(first)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(other)), Map.of()).andExpect(status().isConflict());
        send(delete(grantPath(first)), null).andExpect(status().isConflict());
        constraint("ROLE_PERMISSION","CARDINALITY",Map.of("minimum",1,"maximum",1));
        role(Set.of(pageOne), Set.of());
        send(post(AUTHORIZATION + "/roles"), new RoleInput("too-many-"+suffix,"上限","",true,Set.of(),Set.of(loginOne,loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CARDINALITY"));
        send(post(AUTHORIZATION + "/roles"), new RoleInput("too-few-"+suffix,"下限","",true,Set.of(),Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CARDINALITY"));
    }

    @Test
    void malformedBoundsAndPairsAreRejectedBeforePersistence() throws Exception {
        String route = AUTHORIZATION + "/constraints";
        for (Map<String, Object> params : List.<Map<String, Object>>of(Map.of(), Map.of("minimum", -1),
                Map.of("maximum", 2147483648L), Map.of("maximum", "4"), Map.of("minimum", 1.25),
                Map.of("maximum", 2, "kind", "LOCAL"), Map.of("maximum", 2, "kind", "DOMAIN"),
                Map.of("maximum", 2, "departmentId", 1), Map.of("maximum", 2, "applicationId", 0),
                Map.of("maximum", 2, "userId", "3"), Map.of("maximum", 2, "roleId", 1.5))) {
            send(post(route), Map.of("scope","USER_ROLE", "type","CARDINALITY", "params",params, "enabled",true))
                    .andExpect(status().isBadRequest());
        }
        for (boolean exclusion : List.of(true, false)) {
            String type = exclusion ? "MUTUAL_EXCLUSION" : "CO_OCCURRENCE";
            String a = exclusion ? "leftPermissionId" : "requiredPermissionId";
            String b = exclusion ? "rightPermissionId" : "companionPermissionId";
            for (Map<String, Object> params : List.<Map<String, Object>>of(Map.of(a, loginOne), Map.of(b, loginTwo),
                    Map.of(a, loginOne, b, "2"), Map.of(a, -1, b, loginTwo), Map.of(a, 1, b, 1))) {
                send(post(route), Map.of("scope","ROLE_PERMISSION", "type",type, "params",params, "enabled",true))
                        .andExpect(status().isBadRequest());
            }
            constraint("ROLE_PERMISSION", type, Map.of(a, 2147483648L, b, 2147483649L));
        }
        send(get(route), null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void statusChecksSubjectApplicationAndEnabledBoundaries() throws Exception {
        String route = AUTHORIZATION + "/constraints/status";
        send(get(route), null).andExpect(status().isBadRequest());
        send(get(route).param("userId", "1").param("roleId", "1"), null).andExpect(status().isBadRequest());
        long role = role(Set.of(loginOne), Set.of());
        long id = constraint("ROLE_PERMISSION", "CARDINALITY", Map.of("roleId", role, "applicationId", a1, "maximum", 0));
        constraint("ROLE_PERMISSION", "CARDINALITY", Map.of("roleId", 2147483648L, "minimum", 0));
        send(get(route).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules.length()").value(1))
                .andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(get(route).param("roleId", Long.toString(role)).param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
        send(get(route).param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(id));
        send(put(AUTHORIZATION + "/constraints/" + id + "/enabled"), Map.of("enabled", false)).andExpect(status().isOk());
        send(get(route).param("roleId", Long.toString(role)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rules").isEmpty());
    }
    @Autowired private com.melonhub.rbac.service.port.audit.AuditSealUseCase sealer;

    @Test
    @org.junit.jupiter.api.DisplayName("R25 POST /auth/audit-logs 按应用隔离幂等键并返回可查询的哈希审计记录")
    void writesIdempotentCourseAuditWithinItsApplication() throws Exception {
        String AUDIT_PATH = "/auth/audit-logs";
        String username = "audit-write-" + suffix;
        long department = r.department(new Requests.Department("课程写入部门", "audit-write-dept-" + suffix), null, "test");
        long other = a2;
        user = identity.provisionUser(new Requests.User("审计写入教师", username, "", List.of(department)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long audit = permission(course, login, "AV", PermissionKind.PAGE);
        long loginRole = role(Set.of(login), Set.of());
        long auditRole = role(Set.of(audit), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(auditRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String auditPath = "/auth/audit-logs";
        String scope = AUTHORIZATION + "/users/" + user + "/applications/" + course + "/audit-scope";
        String catalogPath = AUTHORIZATION + "/applications/" + course + "/api-catalog";
        long operation = responseId(send(post(catalogPath),
                new OperationInput("queryAuditLogs", "查审计", Method.GET, "/audit-logs", true, "AV"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        String mapping = catalogPath + "/" + operation + "/permissions";
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        String courseKey = (String) r.createKey(course, new Requests.ApiKey("课程审计调用", null), "test").get("apiKey");
        String otherKey = (String) r.createKey(other, new Requests.ApiKey("其他应用审计调用", null), "test").get("apiKey");
        String requestId = java.util.UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("requestId", requestId, "type", "score_changed", "objectType", "course",
                "objectId", "cpm-course-42", "target", "课程 42", "departmentId", department, "before", Map.of("score", 70), "after", Map.of("score", 80));

        r.audit(username, "OTHER_APPLICATION_EVENT", "其他应用事件", department, other);
        Long otherEventId = db.queryForObject("SELECT MAX(id) FROM audit_events WHERE application_id=?", Long.class, other);
        db.update("UPDATE audit_events SET request_id=? WHERE id=?", requestId, otherEventId);

        MockHttpServletResponse first = mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long eventId = mapper.readTree(first.getContentAsByteArray()).get("id").asLong();
        mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(eventId));

        Map<String, Object> changedBody = Map.of("requestId", requestId, "type", "score_changed", "objectType", "course",
                "objectId", "cpm-course-42", "target", "课程 42 变更", "before", Map.of("score", 70), "after", Map.of("score", 80));
        mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(changedBody)))
                .andExpect(status().isConflict());
        mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", otherKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                course, requestId)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                other, requestId)).isEqualTo(1);
        mvc.perform(get(AUDIT_PATH).header("Authorization", token).param("target", "课程 42"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("score_changed"));
        sealer.sealNow();
        Long sequence = db.queryForObject("SELECT seal_seq FROM audit_events WHERE id=?", Long.class, eventId);
        assertThat(sealer.verify(sequence, 10_000).get("ok")).isEqualTo(true);
    }

    @Autowired private com.melonhub.rbac.service.port.governance.GovernanceUseCase governance;

    @Test
    void departmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplications() throws Exception {
        long d2 = r.department(new Requests.Department("调入部门", "next-" + suffix), null, "test");
        String username = "transfer-" + suffix;
        user = identity.provisionUser(new Requests.User("员工", username, "", List.of(d1)), PASSWORD, "test");
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String grantId = mapper.readTree(send(put(grantPath(role)), Map.of()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("grantId").asText();
        String bearer = "Bearer " + mapper.readTree(mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("s1-" + suffix, "s2-" + suffix)))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        for (List<Long> memberships : List.of(List.of(d2), List.of(d1, d2), List.<Long>of())) {
            r.user(new Requests.User("员工", username, "", memberships), user, "test");
            persistence.flush();
            persistence.clear();
            send(get(AUTHORIZATION + "/users/" + user + "/roles"), null)
                    .andExpect(jsonPath("$[0].grantId").value(grantId)).andExpect(jsonPath("$.length()").value(1));
            for (long app : List.of(a1, a2)) {
                send(get(effectivePath(app)), null).andExpect(status().isOk()).andExpect(jsonPath("$.loginAllowed").value(true));
            }
            mvc.perform(get("/auth/me").header("Authorization", bearer).header("X-MelonHub-Application", "s1-" + suffix))
                    .andExpect(status().isOk());
        }
        send(delete("/api/admin/users/" + user + "/sessions"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.revoked").value(1));
        mvc.perform(get("/auth/me").header("Authorization", bearer).header("X-MelonHub-Application", "s1-" + suffix))
                .andExpect(status().isUnauthorized());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }

    @Test
    void emptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannot() throws Exception {
        long dept = r.department(new Requests.Department("待移除", "empty-" + suffix), null, "test");
        r.user(new Requests.User("员工", "global-user-" + suffix, "", List.of(dept)), user, "test");
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(delete("/api/admin/departments/" + dept), null).andExpect(status().isConflict());
        r.user(new Requests.User("员工", "global-user-" + suffix, "", List.of()), user, "test");
        send(delete("/api/admin/departments/" + dept), null).andExpect(status().is2xxSuccessful());
        send(delete("/api/admin/applications/" + a1), null).andExpect(status().isConflict());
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
        for (String path : List.of("/roles", "/permissions", "/assignments", "/domains/copy", "/manifest")) {
            send(get("/api/admin" + path), null).andExpect(status().isNotFound());
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_functions WHERE code LIKE 'domain.%'", Integer.class)).isZero();
    }

    @Test
    void renameAndDisableInvalidateExistingSessionsWithoutRemovingGrants() throws Exception {
        String username = "rename-" + suffix;
        user = identity.provisionUser(new Requests.User("课程员工", username, "", List.of(d1)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long teacher = role(Set.of(login), Set.of());
        send(put(grantPath(teacher)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        r.user(new Requests.User("新姓名", username, "", List.of(d1)), user, "test");
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk());
        r.user(new Requests.User("新姓名", username + "-new", "", List.of(d1)), user, "test");
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        String next = courseToken(username + "-new");
        r.userStatus(user, false, "test");
        mvc.perform(get("/auth/me").header("Authorization", next)).andExpect(status().isUnauthorized());
        r.userStatus(user, true, "test");
        mvc.perform(get("/auth/me").header("Authorization", next)).andExpect(status().isUnauthorized());
        String fresh = courseToken(username + "-new");
        mvc.perform(get("/auth/me").header("Authorization", fresh)).andExpect(status().isOk());
    }

    @Test
    void retiringCrossApplicationRoleRevokesBothApplicationsWithoutChangingMembership() throws Exception {
        long id = role(Set.of(loginOne, loginTwo), Set.of());
        long rule = constraint("USER_ROLE", "CARDINALITY", Map.of("maximum", 0));
        send(put(grantPath(id)), Map.of()).andExpect(status().isConflict());
        send(put(AUTHORIZATION + "/constraints/" + rule), Map.of("scope", "USER_ROLE", "type", "CARDINALITY",
                "enabled", true, "params", Map.of("maximum", 1))).andExpect(status().isOk());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(true));
        }
        send(delete(grantPath(id)), null).andExpect(status().isNoContent());
        send(delete(AUTHORIZATION + "/roles/" + id), null).andExpect(status().isNoContent());
        for (long app : List.of(a1, a2)) {
            send(get(effectivePath(app)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        }
        send(get(AUTHORIZATION + "/users/" + user + "/roles"), null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void catalogRetirementRequiresRemovingPermissionMappingBeforeDeletingOperation() throws Exception {
        String catalog = AUTHORIZATION + "/applications/" + a1 + "/api-catalog";
        OperationInput operation = new OperationInput("read-order", "订单", Method.GET, "/orders/{id}", true);
        long id = responseId(send(post(catalog), operation).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        String resource = catalog + "/" + id;
        send(put(resource), new OperationInput(operation.code(), "查看订单", Method.GET, "/orders/{id}", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("查看订单"));
        long permission = permission(a1, pageOne, "orders:read", PermissionKind.BUTTON);
        send(put(resource + "/permissions"), new PermissionMapping(Set.of(permission))).andExpect(status().isOk());
        send(delete(resource), null).andExpect(status().isConflict());
        send(put(resource + "/permissions"), new PermissionMapping(Set.of())).andExpect(status().isOk());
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
        long rule = constraint("ROLE_PERMISSION", "MUTUAL_EXCLUSION",
                Map.of("leftPermissionId", buttonOne, "rightPermissionId", loginTwo));
        send(post(AUTHORIZATION + "/roles"), new RoleInput("bad-child", "冲突", "", true, Set.of(reader), Set.of(loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_MUTUAL_EXCLUSION"));
        send(get(AUTHORIZATION + "/constraints/status").param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].constraintId").value(rule));
        send(put(AUTHORIZATION + "/roles/" + issuer), new RoleInput("edited", "变更", "", true,
                Set.of(), Set.of(buttonOne, loginTwo))).andExpect(status().isConflict());
    }

    @Test
    void editingAncestorChecksEveryExistingChildBeforeWriting() throws Exception {
        long parent = role(Set.of(pageOne), Set.of());
        long middle = role(Set.of(), Set.of(parent));
        long child = role(Set.of(buttonOne), Set.of(middle));
        constraint("ROLE_PERMISSION", "MUTUAL_EXCLUSION",
                Map.of("leftPermissionId", buttonOne, "rightPermissionId", loginTwo));
        send(put(AUTHORIZATION + "/roles/" + parent), new RoleInput("parent", "查询", "", true, Set.of(), Set.of(loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_MUTUAL_EXCLUSION"));
        send(get(AUTHORIZATION + "/constraints/status").param("roleId", Long.toString(child)), null)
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
        constraint("USER_ROLE", "MUTUAL_EXCLUSION", Map.of("leftRoleId", left, "rightRoleId", right));
        send(put(grantPath(right)), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONSTRAINT_MUTUAL_EXCLUSION"));
        send(put(AUTHORIZATION + "/roles/" + third), new RoleInput("third", "新增继承", "", true, Set.of(right), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_MUTUAL_EXCLUSION"));
        constraint("USER_ROLE", "CARDINALITY", Map.of("maximum", 2));
        send(get(AUTHORIZATION + "/constraints/status").param("userId", Long.toString(user)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].code").value("CONSTRAINT_CARDINALITY"));
    }

    @Test
    void inheritedCompanionCountsOnceAcrossDiamondWithoutAutomaticMenuAncestors() throws Exception {
        long parent = role(Set.of(pageOne), Set.of());
        long left = role(Set.of(), Set.of(parent));
        long right = role(Set.of(), Set.of(parent));
        constraint("ROLE_PERMISSION", "CO_OCCURRENCE", Map.of("requiredPermissionId", buttonOne, "companionPermissionId", pageOne));
        constraint("ROLE_PERMISSION", "CARDINALITY", Map.of("applicationId", a1, "maximum", 2));
        long child = role(Set.of(buttonOne), Set.of(left, right));
        send(get(AUTHORIZATION + "/constraints/status").param("roleId", Long.toString(child)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
        send(put(AUTHORIZATION + "/roles/" + parent), new RoleInput("parent", "父角色", "", true, Set.of(), Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CO_OCCURRENCE"));
    }
}
