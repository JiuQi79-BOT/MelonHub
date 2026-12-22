package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.melonhub.rbac.identity.IdentityTokenService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R23 独立用例。 */
class R23_RIdentityTokenRejectsTamperingAndWrongAudienceUnitTest extends R23_IdentityJwtTokenUnitFixture {
    @Test
    @DisplayName("R23 统一身份 JWT 拒绝篡改签名与目标系统不匹配的令牌")
    void RIdentityTokenRejectsTamperingAndWrongAudience() {
        IdentityTokenService service = new IdentityTokenService(
                "test-secret-test-secret-test-secret",
                "https://identity.test",
                7200
        );
        String token = service.issue("sso-u1001", List.of("course-project-management"), Instant.now());

        assertThatThrownBy(() -> service.verify(token + "x", "course-project-management"))
                .isInstanceOf(IdentityTokenService.InvalidTokenException.class);
        assertThatThrownBy(() -> service.verify(token, "other-system"))
                .isInstanceOf(IdentityTokenService.InvalidTokenException.class);
    }
}
