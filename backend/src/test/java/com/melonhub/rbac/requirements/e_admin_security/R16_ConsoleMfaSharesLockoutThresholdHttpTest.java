package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.security.Totp;
import org.junit.jupiter.api.Test;

class R16_ConsoleMfaSharesLockoutThresholdHttpTest extends UnifiedConsoleLockoutHttpFixture {
    @Test
    void absentTotpDoesNotCountButWrongTotpSharesThePasswordFailureThreshold() throws Exception {
        String secret = enrollMfa();
        String badCode = java.util.stream.IntStream.range(0, DISTINCT_TOTP_CANDIDATES)
                .mapToObj(number -> "%06d".formatted(number))
                .filter(code -> Totp.verify(secret, code) == null).findFirst().orElseThrow();

        assertCode(signIn(target, WRONG, null, UNAUTHORIZED), UNAUTHORIZED_CODE);
        for (int count = 1; count < MAX_FAILURES - 1; count++) {
            assertCode(signIn(target, PASSWORD, badCode, UNAUTHORIZED), MFA_INVALID);
        }
        assertThat(failures()).isEqualTo(MAX_FAILURES - 1);
        for (int count = 0; count < MAX_FAILURES; count++) {
            assertCode(signIn(target, PASSWORD, null, UNAUTHORIZED), MFA_REQUIRED);
        }
        assertThat(failures()).isEqualTo(MAX_FAILURES - 1);
        assertThat(lockExpiry()).isNull();

        assertCode(signIn(target, PASSWORD, badCode, FORBIDDEN), LOCKED_CODE);
        assertThat(lockExpiry()).isNotNull();
        assertCode(signIn(target, PASSWORD, null, FORBIDDEN), LOCKED_CODE);
    }
}
