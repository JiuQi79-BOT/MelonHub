package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

class R16_CurrentConsoleSignInProfileAndLogoutHttpTest extends UnifiedConsoleLockoutHttpFixture {
    @Test
    void currentConsoleOnlySignsInReadsProfileAndEndsTheSameSession() throws Exception {
        JsonNode session = signIn(target, PASSWORD, null, OK);
        assertThat(session.required("userId").longValue()).isEqualTo(targetId);
        String token = BEARER + session.required("accessToken").asText();
        JsonNode profile = call(get(PROFILE).header(AUTHORIZATION, token), null, OK);
        assertThat(profile.required("id").longValue()).isEqualTo(targetId);
        assertThat(profile.required("username").asText()).isEqualTo(target);
        call(post(LOGOUT).header(AUTHORIZATION, token), null, NO_CONTENT);
        call(get(PROFILE).header(AUTHORIZATION, token), null, UNAUTHORIZED);
        call(post(LOGOUT).header(AUTHORIZATION, token), null, UNAUTHORIZED);
    }
}
