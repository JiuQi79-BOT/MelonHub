package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.identity.IdentityTokenService;

/** 统一身份 JWT 的签发与校验行为测试，对应 R23。 */
abstract class R23_IdentityJwtTokenUnitFixture {
    protected static final String SECRET = "test-secret-test-secret-test-secret";
    protected static final String ISSUER = "https://identity.test", OTHER_ISSUER = "https://other-issuer.test";
    protected static final String SUBJECT = "sso-u1001", AUDIENCE = "course-project-management", OTHER_AUDIENCE = "other-system";
    protected static final int LIFETIME_SECONDS = 7200, MINIMUM_LIFETIME = 1, INVALID_LIFETIME = 0, SEGMENTS = 3;
    protected static final long FUTURE_ISSUE_SECONDS = 120;
    protected static final String MINIMUM_SECRET = "s".repeat(32), SHORT_SECRET = "s".repeat(31);
    protected static final String EMPTY = "", APPENDED = "x";
    protected final IdentityTokenService service = new IdentityTokenService(SECRET, ISSUER, LIFETIME_SECONDS);

    protected void assertInvalid(String token, String audience) {
        assertThatThrownBy(() -> service.verify(token, audience))
                .isInstanceOf(IdentityTokenService.InvalidTokenException.class);
    }
}
