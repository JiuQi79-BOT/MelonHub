package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Totp;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R17_UnifiedMfaTransitionsHttpTest extends UnifiedConsoleSecurityHttpFixture {
    @Test
    void unifiedMfaRejectsInvalidTransitionsAndAcceptsAdjacentTimeStep() throws Exception {
        String username = external + CONSOLE_SUFFIX;
        provision(username, Set.of(CONSOLE_LOGIN));
        String token = bearer(signIn(username, PASSWORD, null, OK));

        exchange(post(SETUP), null, UNAUTHORIZED);
        exchange(post(CONFIRM).header("Authorization", token), Map.of("code", NO_CODE), BAD);
        exchange(post(DISABLE).header("Authorization", token), new Requests.MfaDisable(PASSWORD, NO_CODE), BAD);
        JsonNode pending = exchange(post(SETUP).header("Authorization", token), null, OK);
        String secret = pending.required("secret").asText();
        assertThat(pending.required("uri").asText()).startsWith("otpauth://totp/");
        long step = Totp.currentStep();
        String expired = Totp.codeAt(secret, step - EXPIRED_STEP);
        while (Totp.verify(secret, expired) != null) {
            expired = Totp.codeAt(secret, --step - EXPIRED_STEP);
        }
        JsonNode denied = exchange(post(CONFIRM).header("Authorization", token), Map.of("code", expired), BAD);
        assertThat(denied.required("code").asText()).isEqualTo(CODE_INVALID);
        String current = Totp.codeAt(secret, Totp.currentStep());
        exchange(post(CONFIRM).header("Authorization", token), Map.of("code", current), OK);
        exchange(get(PROFILE).header("Authorization", token), null, UNAUTHORIZED);
        assertThat(signIn(username, PASSWORD, null, UNAUTHORIZED).required("code").asText()).isEqualTo(CODE_REQUIRED);

        // Leave an unused time step under the same secret to exercise clock drift without sleeping.
        long accepted = Totp.currentStep() + PRIOR_STEP;
        db.update("UPDATE identity_credentials SET mfa_last_step=? WHERE user_id=?", accepted - PRIOR_STEP, user);
        String adjacent = Totp.codeAt(secret, accepted);
        String secondToken = bearer(signIn(username, PASSWORD, adjacent, OK));
        exchange(post(SETUP).header("Authorization", secondToken), null, CONFLICT);
        var disable = post(DISABLE).header("Authorization", secondToken);
        JsonNode wrongPassword = exchange(disable, new Requests.MfaDisable(WRONG_PASSWORD, adjacent), BAD);
        assertThat(wrongPassword.required("code").asText()).isEqualTo("BAD_CREDENTIALS");
        JsonNode replay = exchange(disable, new Requests.MfaDisable(PASSWORD, adjacent), BAD);
        assertThat(replay.required("code").asText()).isEqualTo(CODE_INVALID);
        assertThat(exchange(get(PROFILE).header("Authorization", secondToken), null, OK).required("mfaEnabled").asBoolean())
                .isTrue();
    }
}
