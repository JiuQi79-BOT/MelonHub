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

class ConsoleSignsInAsUnifiedUserAndChecksItsApplicationPermissionForEveryRequestIntegrationTest extends GlobalAuthorizationIntegrationFixture {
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
}
