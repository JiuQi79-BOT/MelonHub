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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class UnifiedConsoleTotpRequiresAndConsumesEachCodeOnceAcrossSessionsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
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
}
