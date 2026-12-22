package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.dto.Requests.IdentityLogin;
import com.melonhub.rbac.dto.Requests.IdentityPassword;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.Set;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Administrators graded by department: the account tree and what department-limited administrators can see and change. 对应需求：R1、R18、R19、R24（见 doc/requirements.md）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
abstract class R19_AdminTreeIntegrationFixture {
    static final String PASSWORD = "Tree-Test-Passw0rd";
    static final List<String> DEPARTMENT_FUNCTIONS = List.of("org.view", "authorization.view", "authorization.configure", "authorization.assign",
            "governance.view", "request.approve", "review.manage", "audit.view", "user.status");
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AuthUseCase auth;
    @Autowired RbacUseCase r;
    @Autowired com.melonhub.rbac.service.port.authorization.AuthorizationUseCase authorization;
    @Value("${melonhub.admin-username}") String bootstrap;

    String s, top, managerRole, departmentRole;
    long d1, d2, d3, a1, inBoth, inD1, inD2;

    @BeforeEach void fixture() throws Exception {
        s = Credentials.token().substring(0, 8).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "x");
        d1 = r.department(new Requests.Department("Tree One", "t1-" + s), null, "test");
        d2 = r.department(new Requests.Department("Tree Two", "t2-" + s), null, "test");
        d3 = r.department(new Requests.Department("Tree Three", "t3-" + s), null, "test");
        a1 = ((Number) r.application(new Requests.Application("Tree App", "ta-" + s, ""), "test").get("id")).longValue();
        inBoth = r.user(new Requests.User("Both " + s, "both-" + s, "", List.of(d1, d2)), null, "test");
        inD1 = r.user(new Requests.User("One " + s, "one-" + s, "", List.of(d1)), null, "test");
        inD2 = r.user(new Requests.User("Two " + s, "two-" + s, "", List.of(d2)), null, "test");
        // A super administrator below the bootstrap account sets up the hierarchy through the API.
        auth.createAccount(new Requests.Account("top-" + s, null, AdminPrincipal.SUPER_ADMIN, PASSWORD, true, null), auth.principal(bootstrap));
        top = login("top-" + s);
        String upper = s.toUpperCase(Locale.ROOT);
        managerRole = "MGR_" + upper;
        departmentRole = "DEP_" + upper;
        ArrayList<String> managerFunctions = new ArrayList<>(DEPARTMENT_FUNCTIONS);
        managerFunctions.addAll(List.of("account.manage", "application.manage"));
        as(top, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(managerRole, "部门经理", "", managerFunctions)).andExpect(status().isOk());
        as(top, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(departmentRole, "部门管理员", "", DEPARTMENT_FUNCTIONS)).andExpect(status().isOk());
    }

    String login(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(body).get("token").asText();
    }

    ResultActions as(String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        return mvc.perform(request);
    }

    JsonNode json(ResultActions result) throws Exception { return mapper.readTree(result.andReturn().getResponse().getContentAsString()); }

    /** An account body; departments null means all departments. */
    Map<String, Object> account(String name, String role, String kind, List<Long> departments) {
        HashMap<String, Object> body = new HashMap<String, Object>(Map.of("username", name + "-" + s, "role", role, "password", PASSWORD, "kind", kind));
        if (departments == null) body.put("allDepartments", true);
        else { body.put("allDepartments", false); body.put("departmentIds", departments); }
        return body;
    }

}
