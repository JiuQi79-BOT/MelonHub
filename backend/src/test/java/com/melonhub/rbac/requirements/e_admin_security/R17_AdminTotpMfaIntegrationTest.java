package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.Totp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R17（见 doc/requirements.md）。 */
class R17_AdminTotpMfaIntegrationTest extends GovernanceIntegrationSupport {

    private static final String USER_PREFIX = "mfa-", USER_NAME = "MFA 用户", ROLE = "AUDITOR";
    private static final String PASSWORD = "mfa-password-123", INVALID = "MFA_INVALID", REQUIRED = "MFA_REQUIRED";
    private static final int SUFFIX_LENGTH = 8, ADJACENT_STEP = 1;
    private static final String URI_PREFIX = "otpauth://totp/MelonHub:";

    @DisplayName("R17 两步验证要求有效口令且禁止同一口令重放")
    @Test void mfaRequiresCurrentCodeAndNeverReplaysOne() {
        AdminPrincipal root = auth.principal(bootstrap);
        String username = USER_PREFIX + Credentials.token().substring(0, SUFFIX_LENGTH);

        auth.createAccount(new Requests.Account(username, USER_NAME, ROLE, PASSWORD, true, null), root);
        AdminPrincipal principal = auth.principal(username);
        String beforeEnable = (String) auth.login(new Requests.Login(username, PASSWORD)).get("token");
        Map<String, Object> setup = auth.setupMfa(principal);
        String secret = (String) setup.get("secret");
        assertThat((String) setup.get("uri")).contains(URI_PREFIX + username);
        String invalidCode = java.util.stream.IntStream.range(0, 4)
                .mapToObj(candidate -> "%06d".formatted(candidate))
                .filter(candidate -> Totp.verify(secret, candidate) == null).findFirst().orElseThrow();
        assertThatThrownBy(() -> auth.confirmMfa(principal, invalidCode)).isInstanceOf(ApiException.class);
        auth.confirmMfa(principal, Totp.codeAt(secret, Totp.currentStep()));
        assertThatThrownBy(() -> auth.admin("Bearer " + beforeEnable)).isInstanceOf(ApiException.class);
        // Without a code the login is refused with MFA_REQUIRED.
        assertThatThrownBy(() -> auth.login(new Requests.Login(username, PASSWORD)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(REQUIRED);
        String code = Totp.codeAt(secret, Totp.currentStep() + ADJACENT_STEP);
        String beforeDisable = (String) auth.login(new Requests.Login(username, PASSWORD, code)).get("token");
        assertThat(auth.admin("Bearer " + beforeDisable).username()).isEqualTo(username);
        // The same code can never sign in twice, even inside its acceptance window.
        assertThatThrownBy(() -> auth.login(new Requests.Login(username, PASSWORD, code)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(INVALID);
        // Turning MFA off needs a fresh code too; the one just used to sign in is refused.
        assertThatThrownBy(() -> auth.disableMfa(principal, new Requests.MfaDisable(PASSWORD, code)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(INVALID);
        // Stand in for the next 30 s window instead of sleeping until it arrives.
        db.update("UPDATE admin_accounts SET mfa_last_step=mfa_last_step-1 WHERE username=?", username);
        auth.disableMfa(principal, new Requests.MfaDisable(PASSWORD, code));
        assertThatThrownBy(() -> auth.admin("Bearer " + beforeDisable)).isInstanceOf(ApiException.class);
        String beforeReset = (String) auth.login(new Requests.Login(username, PASSWORD)).get("token");
        auth.resetMfa(principal.id(), root);
        assertThatThrownBy(() -> auth.admin("Bearer " + beforeReset)).isInstanceOf(ApiException.class);
    }
}
