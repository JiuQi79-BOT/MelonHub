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

@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
abstract class GlobalAuthorizationIntegrationFixture extends SecurityIntegrationSupport {
    static final String AUTHORIZATION = "/api/admin/authorization";
    @Autowired IdentityUseCase identity;
    @Autowired WebhookUseCase webhooks;
    String operator;
    long user;
    long loginOne;
    long loginTwo;
    long pageOne;
    long buttonOne;

    @BeforeEach
    void authorizationFixture() throws Exception {
        operator = login(account(AdminPrincipal.SUPER_ADMIN, null));
        user = r.user(new Requests.User("员工", "global-user-" + suffix, "", List.of()), null, "test");
        loginOne = permission(a1, null, "login", PermissionKind.LOGIN);
        loginTwo = permission(a2, null, "login", PermissionKind.LOGIN);
        pageOne = permission(a1, loginOne, "orders", PermissionKind.PAGE);
        buttonOne = permission(a1, pageOne, "orders:approve", PermissionKind.BUTTON);
    }

    long roleChangeHook(long applicationId) {
        return ((Number) webhooks.create(applicationId, new Requests.Webhook("角色分配变更", "http://127.0.0.1:1/hook",
                null, List.of("user.roles.changed"), true), "test").get("id")).longValue();
    }

    void assertUserEvents(long hook, long applicationId, long roleId, String externalId) throws Exception {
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

    long responseId(byte[] response) throws Exception {
        return mapper.readTree(response).get("id").asLong();
    }

    long courseApplication() {
        return ((Number) r.application(new Requests.Application("课程系统", "course-project-management", ""), "test")
                .get("id")).longValue();
    }

    String courseToken(String username) throws Exception {
        MockHttpServletResponse response = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("course-project-management")))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
    }

    long permission(long app, Long parent, String code, PermissionKind kind) throws Exception {
        MockHttpServletResponse response = send(post(permissionPath(app)), input(parent, code, kind, true)).andExpect(status().isCreated())
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    long role(Set<Long> permissions, Set<Long> parents) throws Exception {
        RoleInput body = new RoleInput("role-" + java.util.UUID.randomUUID(), "岗位", "", true, parents, permissions);
        MockHttpServletResponse response = send(post(AUTHORIZATION + "/roles"), body).andExpect(status().isCreated()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
    }

    org.springframework.test.web.servlet.ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", operator);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        return mvc.perform(request);
    }

    PermissionInput input(Long parent, String code, PermissionKind kind, boolean enabled) {
        return new PermissionInput(parent, code, code, kind, null, 0, enabled);
    }

    String permissionPath(long app) { return AUTHORIZATION + "/applications/" + app + "/permissions"; }
    String grantPath(long role) { return AUTHORIZATION + "/users/" + user + "/roles/" + role; }
    String effectivePath(long app) { return AUTHORIZATION + "/users/" + user + "/applications/" + app + "/permissions"; }

    @Autowired jakarta.persistence.EntityManager persistence;

    long constraint(String scope, String type, Map<String, Object> params) throws Exception {
        byte[] body = send(post(AUTHORIZATION + "/constraints"), Map.of("scope", scope, "type", type,
                "enabled", true, "params", params)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray();
        return mapper.readTree(body).get("id").asLong();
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


    @Autowired com.melonhub.rbac.service.port.audit.AuditSealUseCase sealer;

    @Autowired com.melonhub.rbac.service.port.governance.GovernanceUseCase governance;

}
