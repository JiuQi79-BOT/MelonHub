package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthorizationReaderCanSelectOnlyItsApplicationWithoutOrganizationReadIntegrationTest extends GlobalAuthorizationIntegrationFixture {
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
}
