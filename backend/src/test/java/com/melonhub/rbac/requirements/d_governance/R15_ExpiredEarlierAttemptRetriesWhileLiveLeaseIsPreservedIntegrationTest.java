package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_ExpiredEarlierAttemptRetriesWhileLiveLeaseIsPreservedIntegrationTest extends R15_WebhookLeaseDaoIntegrationFixture {
    @DisplayName("R15 非末次过期租约自动重试且未过期租约受保护")
    @Test void expiredEarlierAttemptRetriesWhileLiveLeaseIsPreserved() {
        long expired = insert(SENDING, SENDING_ATTEMPT, RECENT, EXPIRED);
        long live = insert(SENDING, SENDING_ATTEMPT, RECENT, LIVE);
        assertThat(dao.requeueStale(MAX_ATTEMPTS)).isGreaterThanOrEqualTo(1);

        assertThat(status(expired)).isEqualTo(PENDING);
        assertThat(dao.claim(expired, SENDING_ATTEMPT)).isEqualTo(1);
        assertThat(dao.delivered(expired, SENDING_ATTEMPT, ACCEPTED)).isZero();
        assertThat(dao.delivered(expired, SENDING_ATTEMPT + 1, ACCEPTED)).isEqualTo(1);
        assertThat(status(live)).isEqualTo(SENDING);
    }
}
