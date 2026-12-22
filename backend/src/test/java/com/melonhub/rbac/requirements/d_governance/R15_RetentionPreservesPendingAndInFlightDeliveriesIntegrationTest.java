package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_RetentionPreservesPendingAndInFlightDeliveriesIntegrationTest extends R15_WebhookLeaseDaoIntegrationFixture {
    @DisplayName("R15 Webhook 保留期清理仅删终态记录并保留待发与在途投递")
    @Test void retentionPreservesPendingAndInFlightDeliveries() {
        long pending = insert(PENDING, PENDING_ATTEMPT, OLD, EXPIRED);
        long sending = insert(SENDING, SENDING_ATTEMPT, OLD, LIVE);
        long delivered = insert(DELIVERED, SUCCESS_ATTEMPT, OLD, EXPIRED);
        long failed = insert(FAILED, MAX_ATTEMPTS, OLD, EXPIRED);
        long recent = insert(DELIVERED, SUCCESS_ATTEMPT, RECENT, EXPIRED);

        assertThat(dao.purge(RETENTION_DAYS, PURGE_BATCH)).isGreaterThanOrEqualTo(2);
        assertThat(db.queryForList("SELECT id FROM webhook_deliveries WHERE webhook_id=? ORDER BY id", Long.class, hook))
                .containsExactly(pending, sending, recent).doesNotContain(delivered, failed);
        // The retained in-flight delivery can still record its outcome after cleanup.
        assertThat(dao.delivered(sending, SENDING_ATTEMPT, ACCEPTED)).isEqualTo(1);
    }
}
