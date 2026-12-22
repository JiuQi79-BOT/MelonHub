package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;
import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class ConsoleSignsInAsUnifiedUserAndChecksItsApplicationPermissionForEveryRequestIntegrationTest extends GlobalAuthorizationIntegrationFixture {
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
}
