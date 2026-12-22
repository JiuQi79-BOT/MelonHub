package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R23_UnifiedPasswordByteLimitHttpTest extends UnifiedConsoleSecurityHttpFixture {
    @Test
    void unifiedPasswordRejectsWrongCurrentAndSeventyThreeBytesBeforeAcceptingSeventyTwo() throws Exception {
        provision(external + CONSOLE_SUFFIX, Set.of(CONSOLE_LOGIN));
        String username = external + CONSOLE_SUFFIX;
        String token = bearer(signIn(username, PASSWORD, null, OK));
        var request = put(CHANGE_PASSWORD).header("Authorization", token);

        exchange(request, new Requests.PasswordChange(WRONG_PASSWORD, MAX_PASSWORD), UNAUTHORIZED);
        exchange(request, new Requests.PasswordChange(PASSWORD, OVER_MAX_PASSWORD), BAD);
        exchange(get(PROFILE).header("Authorization", token), null, OK);
        exchange(request, new Requests.PasswordChange(PASSWORD, MAX_PASSWORD), EMPTY);
        exchange(get(PROFILE).header("Authorization", token), null, UNAUTHORIZED);
        signIn(username, PASSWORD, null, UNAUTHORIZED);

        String fresh = bearer(signIn(username, MAX_PASSWORD, null, OK));
        exchange(post(SIGN_OUT).header("Authorization", fresh), null, EMPTY);
        exchange(post(SIGN_OUT).header("Authorization", fresh), null, UNAUTHORIZED);
    }
}
