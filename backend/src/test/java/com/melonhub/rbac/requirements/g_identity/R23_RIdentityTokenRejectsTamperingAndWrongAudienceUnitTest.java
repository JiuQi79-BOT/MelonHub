package com.melonhub.rbac.requirements.g_identity;

import com.melonhub.rbac.identity.IdentityTokenService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R23_RIdentityTokenRejectsTamperingAndWrongAudienceUnitTest extends R23_IdentityJwtTokenUnitFixture {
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
}
