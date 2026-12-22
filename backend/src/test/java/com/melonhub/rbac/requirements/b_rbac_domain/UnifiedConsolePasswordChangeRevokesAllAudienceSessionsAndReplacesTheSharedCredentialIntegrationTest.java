package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class UnifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredentialIntegrationTest extends GlobalAuthorizationIntegrationFixture {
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
}
