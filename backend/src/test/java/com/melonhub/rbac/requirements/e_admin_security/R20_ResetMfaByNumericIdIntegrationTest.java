package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.Totp;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class R20_ResetMfaByNumericIdIntegrationTest extends R20_AdminAccountIdIntegrationFixture {
    @Test
    void resetsEnrolledMfaByNumericIdAndRevokesThePreviousSession() throws Exception {
        String suffix = Credentials.token().substring(0, SUFFIX_LENGTH);
        String operator = ROOT_PREFIX + suffix;
        String username = USERNAME_PREFIX + suffix;
        auth.createAccount(new Requests.Account(operator, null, ROOT_ROLE, PASSWORD, true, null), auth.principal(bootstrap));
        var principal = auth.principal(operator);
        long id = auth.createAccount(new Requests.Account(username, DISPLAY_NAME, AUDITOR, PASSWORD, true, null), principal);
        String operatorToken = "Bearer " + auth.login(new Requests.Login(operator, PASSWORD)).get("token");
        var subject = auth.principal(username);
        String secret = (String) auth.setupMfa(subject).get("secret");
        auth.confirmMfa(subject, Totp.codeAt(secret, Totp.currentStep()));
        long step = Totp.currentStep();
        db.update(UNUSED_TOTP_STEP, step - 1, id);
        var session = auth.login(new Requests.Login(username, PASSWORD, Totp.codeAt(secret, step)));
        String subjectToken = "Bearer " + session.get("token");
        mvc.perform(get(PROFILE).header(AUTHORIZATION, subjectToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaEnabled").value(true));
        mvc.perform(post(ACCOUNTS + "/" + id + MFA_RESET).header(AUTHORIZATION, subjectToken))
                .andExpect(status().isForbidden());
        mvc.perform(post(ACCOUNTS + "/" + id + MFA_RESET).header(AUTHORIZATION, operatorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
        mvc.perform(get(PROFILE).header(AUTHORIZATION, subjectToken)).andExpect(status().isUnauthorized());
        mvc.perform(post(LEGACY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(new Requests.Login(username, PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }
}
