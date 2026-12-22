package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;

class R16_UnifiedLoginRejectsInvalidCredentialsHttpTest extends UnifiedConsoleLockoutHttpFixture {
    @Test
    void unifiedLoginRejectsUnknownWrongAndDisabledCredentials() throws Exception {
        assertCode(signIn(target + MISSING_SUFFIX, PASSWORD, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
        assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
        String token = BEARER + signIn(target, PASSWORD, null, OK).required("accessToken").asText();
        rbac.userStatus(targetId, false, target);
        call(get(PROFILE).header(AUTHORIZATION, token), null, UNAUTHORIZED);
        assertCode(signIn(target, PASSWORD, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
    }
}
