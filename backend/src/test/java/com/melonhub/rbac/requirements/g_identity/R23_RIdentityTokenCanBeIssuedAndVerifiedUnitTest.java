package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.identity.IdentityTokenService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R23 独立用例。 */
class R23_RIdentityTokenCanBeIssuedAndVerifiedUnitTest extends R23_IdentityJwtTokenUnitFixture {
    @Test
    @DisplayName("R23 统一身份 HS256 JWT 正常签发并校验主体、目标系统与有效期")
    void RIdentityTokenCanBeIssuedAndVerified() {
        IdentityTokenService service = new IdentityTokenService(
                "test-secret-test-secret-test-secret",
                "https://identity.test",
                7200
        );

        String token = service.issue("sso-u1001", List.of("course-project-management"), Instant.now());
        IdentityTokenService.Claims claims = service.verify(token, "course-project-management");

        assertThat(token.split("\\.")).hasSize(3);
        assertThat(claims.subject()).isEqualTo("sso-u1001");
        assertThat(claims.audience()).contains("course-project-management");
        assertThat(claims.expiresAt()).isAfter(Instant.now());
    }
}
