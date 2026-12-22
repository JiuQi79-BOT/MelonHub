package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R15 独立用例。 */
class R15_RetentionPreservesPendingAndInFlightDeliveriesIntegrationTest extends R15_WebhookLeaseDaoIntegrationFixture {
    @DisplayName("R15 Webhook 保留期清理仅删终态记录并保留待发与在途投递")
    @Test
    void retentionPreservesPendingAndInFlightDeliveries() {
        long pending = insert("PENDING", 2, 31, -1);
        long sending = insert("SENDING", 3, 31, 5);
        long delivered = insert("DELIVERED", 1, 31, -1);
        long failed = insert("FAILED", 8, 31, -1);
        long recent = insert("DELIVERED", 1, 1, -1);

        assertThat(dao.purge(30, 5000)).isGreaterThanOrEqualTo(2);
        assertThat(db.queryForList("SELECT id FROM webhook_deliveries WHERE webhook_id=? ORDER BY id", Long.class, hook))
                .containsExactly(pending, sending, recent).doesNotContain(delivered, failed);
        // The retained in-flight delivery can still record its outcome after cleanup.
        assertThat(dao.delivered(sending, 3, 200)).isEqualTo(1);
    }
}
