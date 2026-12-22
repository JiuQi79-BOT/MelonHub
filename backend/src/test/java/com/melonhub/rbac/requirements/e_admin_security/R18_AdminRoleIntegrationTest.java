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
class R18_AdminRoleIntegrationTest {
    private static final String PASSWORD = "Role-Test-Passw0rd";
    private static final String AUDIT_ONLY = "AUDIT_ONLY", TEMPORARY = "TEMP", ROLE_EDITOR = "ROLE_EDITOR";
    private static final String AUDIT_VIEW = "audit.view", ORG_VIEW = "org.view", AUTHORIZATION_VIEW = "authorization.view";
    private static final List<String> AUDITOR_FUNCTIONS = List.of(AUDIT_VIEW);
    private static final List<String> ORG_FUNCTIONS = List.of(ORG_VIEW);
    private static final List<String> EDITOR_FUNCTIONS = List.of("role.manage", AUTHORIZATION_VIEW);
    private static final List<String> PERMITTED_DELEGATION = List.of(AUTHORIZATION_VIEW);
    private static final List<String> UNKNOWN_FUNCTION = List.of("no.such.function");
    private static final Requests.AdminRoleUpdate ADD_ORGANIZATION_VIEW = new Requests.AdminRoleUpdate(
            AUDIT_ONLY, "", List.of(AUDIT_VIEW, ORG_VIEW));
    private static final Requests.AdminRoleUpdate BUILTIN_UPDATE = new Requests.AdminRoleUpdate("平台管理员", "", ORG_FUNCTIONS);
    private static final String UNKNOWN_ROLE = "NO_SUCH_ROLE", UNKNOWN_ROLE_USER = "unknown-role-";
    private static final String OUTSIDE_CODE = "WIDER_", ALLOWED_CODE = "NARROW_", INVALID_CODE = "BAD_";
    private static final String OUTSIDE_NAME = "wider", ALLOWED_NAME = "narrow", INVALID_NAME = "bad";
    private static final int SUFFIX_LENGTH = 8, SINGLE_ASSIGNEE = 1;

    @Autowired MockMvc mvc;
    @Value("${melonhub.admin-username}") String bootstrap;
    @Autowired ObjectMapper mapper;
    @Autowired AuthUseCase auth;
    @Autowired RbacUseCase r;
    /** root is the signed-in super administrator; accounts this test creates are placed below it, so it manages them. */
    String suffix, root, rootUser;

    @BeforeEach void fixture() throws Exception {
        suffix = Credentials.token().substring(0, SUFFIX_LENGTH).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "X");
        rootUser = account("root", "SUPER_ADMIN", null);
        root = login(rootUser);
    }

    private String account(String name, String role, List<Long> applications) {
        String username = name.toLowerCase(Locale.ROOT) + "-" + suffix.toLowerCase(Locale.ROOT);
        auth.createAccount(new Requests.Account(username, null, role, PASSWORD, true, applications), auth.principal(rootUser == null ? bootstrap : rootUser));
        return username;
    }

    private String login(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + mapper.readTree(body).get("token").asText();
    }

    private ResultActions as(String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        return mvc.perform(request);
    }

    private String role(String name, List<String> functions) throws Exception {
        String code = name + "_" + suffix;
        as(root, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(code, name, "", functions)).andExpect(status().isOk());
        return code;
    }

    @DisplayName("R18 自定义管理员角色按功能授权且修改在下一次请求生效")
    @Test void customRoleGrantsExactlyItsFunctionsAndChangesApplyOnTheNextRequest() throws Exception {
        String code = role(AUDIT_ONLY, AUDITOR_FUNCTIONS);
        String token = login(account("auditonly", code, null));
        as(token, get("/api/auth/me"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value(code)).andExpect(jsonPath("$.roleName").value(AUDIT_ONLY))
                .andExpect(jsonPath("$.functions.length()").value(SINGLE_ASSIGNEE)).andExpect(jsonPath("$.functions[0]").value(AUDIT_VIEW));
        as(token, get("/api/admin/audit"), null).andExpect(status().isOk());
        as(token, get("/api/admin/departments"), null).andExpect(status().isForbidden());

        as(root, put("/api/admin/admin-roles/" + code), ADD_ORGANIZATION_VIEW)
                .andExpect(status().isOk());
        as(token, get("/api/admin/departments"), null).andExpect(status().isOk());
        as(token, post("/api/admin/departments"), Map.of("name", "x", "code", "x-" + suffix)).andExpect(status().isForbidden());
        as(root, get("/api/admin/admin-roles"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='" + code + "')].accountCount").value(SINGLE_ASSIGNEE));
    }

    @DisplayName("R18 内置角色不可修改删除且正在使用的角色不可删除")
    @Test void builtinRolesCannotBeChangedAndRolesInUseCannotBeDeleted() throws Exception {
        as(root, put("/api/admin/admin-roles/ADMIN"), BUILTIN_UPDATE).andExpect(status().isBadRequest());
        as(root, delete("/api/admin/admin-roles/AUDITOR"), null).andExpect(status().isBadRequest());
        String code = role(TEMPORARY, ORG_FUNCTIONS);
        String user = account("temp", code, null);
        as(root, delete("/api/admin/admin-roles/" + code), null).andExpect(status().isConflict());
        as(root, delete("/api/admin/accounts/" + auth.principal(user).id()), null).andExpect(status().isOk());
        as(root, delete("/api/admin/admin-roles/" + code), null).andExpect(status().isOk());
        as(root, delete("/api/admin/admin-roles/" + code), null).andExpect(status().isNotFound());
    }

    @DisplayName("R18 管理员不可在角色中授予自己不拥有的功能")
    @Test void operatorsCannotGrantFunctionsTheyDoNotHold() throws Exception {
        String managerRole = role(ROLE_EDITOR, EDITOR_FUNCTIONS);
        String manager = login(account("editor", managerRole, null));
        as(manager, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(OUTSIDE_CODE + suffix, OUTSIDE_NAME, "", AUDITOR_FUNCTIONS))
                .andExpect(status().isForbidden());
        as(manager, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(ALLOWED_CODE + suffix, ALLOWED_NAME, "", PERMITTED_DELEGATION))
                .andExpect(status().isOk());
        as(root, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(INVALID_CODE + suffix, INVALID_NAME, "", UNKNOWN_FUNCTION))
                .andExpect(status().isBadRequest());
        as(root, post("/api/admin/accounts"), Map.of("username", UNKNOWN_ROLE_USER + suffix.toLowerCase(Locale.ROOT), "role", UNKNOWN_ROLE, "password", PASSWORD))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("R19 软件管理范围属于账号而非管理员角色")
    @Test void applicationScopeBelongsToTheAccountNotTheRole() throws Exception {
        long dept = r.department(new Requests.Department("Scope", "scope-" + suffix), null, "test");
        long a1 = ((Number) r.application(new Requests.Application("ScopeOne", "sa1-" + suffix, ""), "test").get("id")).longValue();
        long a2 = ((Number) r.application(new Requests.Application("ScopeTwo", "sa2-" + suffix, ""), "test").get("id")).longValue();
        String limited = login(account("limited", "ADMIN", List.of(a1)));
        as(limited, get("/api/auth/me"), null).andExpect(jsonPath("$.allApplications").value(false)).andExpect(jsonPath("$.applicationIds[0]").value(a1));
        as(limited, get("/api/admin/authorization/applications/" + a1 + "/permissions"), null).andExpect(status().isOk());
        as(limited, get("/api/admin/authorization/applications/" + a2 + "/permissions"), null).andExpect(status().isForbidden());
        as(limited, get("/api/admin/applications"), null).andExpect(jsonPath("$.length()").value(SINGLE_ASSIGNEE));
        // A platform function stays platform-wide: the limit only applies to per-application operations.
        as(limited, post("/api/admin/departments"), Map.of("name", "d", "code", "d-" + suffix)).andExpect(status().isOk());
    }
}
