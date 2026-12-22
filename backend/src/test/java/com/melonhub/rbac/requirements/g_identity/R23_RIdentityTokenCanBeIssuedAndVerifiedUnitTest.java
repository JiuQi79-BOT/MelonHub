package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.identity.IdentityTokenService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R23_RIdentityTokenCanBeIssuedAndVerifiedUnitTest extends R23_IdentityJwtTokenUnitFixture {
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
}
