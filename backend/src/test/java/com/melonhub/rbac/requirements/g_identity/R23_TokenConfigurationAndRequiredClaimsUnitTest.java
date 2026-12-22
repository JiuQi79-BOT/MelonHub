package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.identity.IdentityTokenService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class R23_TokenConfigurationAndRequiredClaimsUnitTest extends R23_IdentityJwtTokenUnitFixture {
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
}
