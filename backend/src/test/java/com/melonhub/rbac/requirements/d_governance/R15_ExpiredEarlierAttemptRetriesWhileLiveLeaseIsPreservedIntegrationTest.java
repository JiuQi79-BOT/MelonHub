package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R15 独立用例。 */
class R15_ExpiredEarlierAttemptRetriesWhileLiveLeaseIsPreservedIntegrationTest extends R15_WebhookLeaseDaoIntegrationFixture {
    @DisplayName("R15 非末次过期租约自动重试且未过期租约受保护")
    @Test
    void expiredEarlierAttemptRetriesWhileLiveLeaseIsPreserved() {
        long expired = insert("SENDING", 3, 1, -1);
        long live = insert("SENDING", 3, 1, 5);
        assertThat(dao.requeueStale(8)).isGreaterThanOrEqualTo(1);

        assertThat(status(expired)).isEqualTo("PENDING");
        assertThat(dao.claim(expired, 3)).isEqualTo(1);
        assertThat(dao.delivered(expired, 3, 200)).isZero();
        assertThat(dao.delivered(expired, 4, 200)).isEqualTo(1);
        assertThat(status(live)).isEqualTo("SENDING");
    }
}
