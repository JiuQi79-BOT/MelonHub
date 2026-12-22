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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class UnifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredentialIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void unifiedConsolePasswordChangeRevokesAllAudienceSessionsAndReplacesTheSharedCredential() throws Exception {
        String username = "shared-password-" + suffix;
        String nextPassword = "New-Test-Only-Passw0rd-2026";
        user = identity.provisionUser(new Requests.User("统一凭据", username, "", List.of()), PASSWORD, "test");
        long firstRole = role(Set.of(this.loginOne), Set.of());
        long secondRole = role(Set.of(this.loginTwo), Set.of());
        send(put(grantPath(firstRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(secondRole)), Map.of()).andExpect(status().isOk());

        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long consoleLogin = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, "console.login");
        long consoleRole = role(Set.of(consoleLogin), Set.of());
        send(put(grantPath(consoleRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder appLogin = post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("s1-" + suffix, "s2-" + suffix))));
        String appToken = "Bearer " + mapper.readTree(mvc.perform(appLogin).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        MockHttpServletResponse consoleLoginResponse = send(post("/api/auth/console/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String consoleToken = "Bearer " + mapper.readTree(consoleLoginResponse.getContentAsByteArray()).get("accessToken").asText();

        mvc.perform(put("/api/auth/console/password").header("Authorization", consoleToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new Requests.PasswordChange(PASSWORD, nextPassword))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/auth/me").header("Authorization", appToken).header("X-MelonHub-Application", "s1-" + suffix))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/console/me").header("Authorization", consoleToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", nextPassword))))
                .andExpect(status().isOk());
    }
}
