package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.identity.IdentityTokenService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 统一身份 JWT 的签发与校验行为测试，对应 R23。 */
class R23_IdentityJwtTokenUnitTest {
    private static final String SECRET = "test-secret-test-secret-test-secret";
    private static final String ISSUER = "https://identity.test", OTHER_ISSUER = "https://other-issuer.test";
    private static final String SUBJECT = "sso-u1001", AUDIENCE = "course-project-management", OTHER_AUDIENCE = "other-system";
    private static final int LIFETIME_SECONDS = 7200, MINIMUM_LIFETIME = 1, INVALID_LIFETIME = 0, SEGMENTS = 3;
    private static final long FUTURE_ISSUE_SECONDS = 120;
    private static final String MINIMUM_SECRET = "s".repeat(32), SHORT_SECRET = "s".repeat(31);
    private static final String EMPTY = "", APPENDED = "x";
    private final IdentityTokenService service = new IdentityTokenService(SECRET, ISSUER, LIFETIME_SECONDS);

    @Test
    @DisplayName("R23 统一身份 JWT 正常签发并校验主体、目标系统与有效期")
    void RIdentityTokenCanBeIssuedAndVerified() {
        Instant issuedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String token = service.issue(SUBJECT, List.of(AUDIENCE, OTHER_AUDIENCE), issuedAt);
        IdentityTokenService.Claims claims = service.verify(token, AUDIENCE);

        assertThat(token.split("\\.")).hasSize(SEGMENTS);
        assertThat(claims.subject()).isEqualTo(SUBJECT);
        assertThat(claims.audience()).containsExactly(AUDIENCE, OTHER_AUDIENCE);
        assertThat(claims.issuedAt()).isEqualTo(issuedAt);
        assertThat(claims.expiresAt()).isEqualTo(issuedAt.plusSeconds(LIFETIME_SECONDS));
        assertThat(service.verify(token, OTHER_AUDIENCE)).isEqualTo(claims);
        assertThat(service.verifyAnyAudience(token)).isEqualTo(claims);
    }

    @Test
    @DisplayName("R23 统一身份 JWT 拒绝篡改签名与目标系统不匹配的令牌")
    void RIdentityTokenRejectsTamperingAndWrongAudience() {
        String token = service.issue(SUBJECT, List.of(AUDIENCE), Instant.now());
        assertInvalid(token + APPENDED, AUDIENCE);
        assertInvalid(token, OTHER_AUDIENCE);
        assertInvalid(EMPTY, AUDIENCE);
        String wrongIssuer = new IdentityTokenService(SECRET, OTHER_ISSUER, LIFETIME_SECONDS)
                .issue(SUBJECT, List.of(AUDIENCE), Instant.now());
        assertInvalid(wrongIssuer, AUDIENCE);
    }

    @Test
    void expiryIsExclusiveAndIssueTimeCannotBeTooFarInTheFuture() {
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        assertInvalid(service.issue(SUBJECT, List.of(AUDIENCE), now.minusSeconds(LIFETIME_SECONDS)), AUDIENCE);
        assertInvalid(service.issue(SUBJECT, List.of(AUDIENCE), now.plusSeconds(FUTURE_ISSUE_SECONDS)), AUDIENCE);
        assertThat(service.verify(service.issue(SUBJECT, List.of(AUDIENCE), now), AUDIENCE).expiresAt())
                .isAfter(now);
    }

    @Test
    void signingConfigurationAndRequiredClaimsRejectValuesOutsideTheirLimits() {
        assertThat(new IdentityTokenService(MINIMUM_SECRET, ISSUER, MINIMUM_LIFETIME)).isNotNull();
        assertThatThrownBy(() -> new IdentityTokenService(SHORT_SECRET, ISSUER, MINIMUM_LIFETIME))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdentityTokenService(MINIMUM_SECRET, ISSUER, INVALID_LIFETIME))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdentityTokenService(MINIMUM_SECRET, EMPTY, MINIMUM_LIFETIME))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.issue(EMPTY, List.of(AUDIENCE), Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.issue(SUBJECT, List.of(), Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private void assertInvalid(String token, String audience) {
        assertThatThrownBy(() -> service.verify(token, audience))
                .isInstanceOf(IdentityTokenService.InvalidTokenException.class);
    }
}
