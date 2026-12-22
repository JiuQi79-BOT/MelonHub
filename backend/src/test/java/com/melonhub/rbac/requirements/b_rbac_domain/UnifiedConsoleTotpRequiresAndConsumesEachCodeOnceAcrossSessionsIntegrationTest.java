package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class UnifiedConsoleTotpRequiresAndConsumesEachCodeOnceAcrossSessionsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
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
}
