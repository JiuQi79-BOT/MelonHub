package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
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

/** Administrator roles configured as sets of console functions. 对应需求：R18、R19（见 doc/requirements.md）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
abstract class R18_AdminRoleIntegrationFixture {
    static final String PASSWORD = "Role-Test-Passw0rd";
    @Autowired MockMvc mvc;
    @Value("${melonhub.admin-username}") String bootstrap;
    @Autowired ObjectMapper mapper;
    @Autowired AuthUseCase auth;
    @Autowired RbacUseCase r;
    /** root is the signed-in super administrator; accounts this test creates are placed below it, so it manages them. */
    String suffix, root, rootUser;

    @BeforeEach void fixture() throws Exception {
        suffix = Credentials.token().substring(0, 8).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "X");
        rootUser = account("root", "SUPER_ADMIN", null);
        root = login(rootUser);
    }

    String account(String name, String role, List<Long> applications) {
        String username = name.toLowerCase(Locale.ROOT) + "-" + suffix.toLowerCase(Locale.ROOT);
        auth.createAccount(new Requests.Account(username, null, role, PASSWORD, true, applications), auth.principal(rootUser == null ? bootstrap : rootUser));
        return username;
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

    String role(String name, List<String> functions) throws Exception {
        String code = name + "_" + suffix;
        as(root, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(code, name, "", functions)).andExpect(status().isOk());
        return code;
    }

}
