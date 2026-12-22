package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class R23_TokenExpiryAndIssueTimeUnitTest extends R23_IdentityJwtTokenUnitFixture {
    @Test
    void expiryIsExclusiveAndIssueTimeCannotBeTooFarInTheFuture() {
        Instant now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        assertInvalid(service.issue(SUBJECT, List.of(AUDIENCE), now.minusSeconds(LIFETIME_SECONDS)), AUDIENCE);
        assertInvalid(service.issue(SUBJECT, List.of(AUDIENCE), now.plusSeconds(FUTURE_ISSUE_SECONDS)), AUDIENCE);
        assertThat(service.verify(service.issue(SUBJECT, List.of(AUDIENCE), now), AUDIENCE).expiresAt())
                .isAfter(now);
    }
}
