package com.melonhub.rbac.requirements.d_governance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_StaleWebhookReadsCannotClaimOrFinishADeliveryIntegrationTest extends R15_WebhookDeliveryIntegrationFixture {
    @DisplayName("R15 租约过期的陈旧 Webhook 读取无法认领或覆写结果")
    @Test void staleWebhookReadsCannotClaimOrFinishADelivery() {
        long hook = ((Number) webhooks.create(a1, STALE_HOOK, ACTOR).get("id")).longValue();
        webhooks.emitAll(ROLE_EVENT, Map.of("userId", u1, "externalId", external));
        long delivery = db.queryForObject("SELECT id FROM webhook_deliveries WHERE webhook_id=?", Long.class, hook);
        assertThat(webhookDao.claim(delivery, 1)).as("attempt count differs from the read").isZero();
        db.update("UPDATE webhook_deliveries SET next_attempt_at=TIMESTAMPADD(MINUTE,5,CURRENT_TIMESTAMP) WHERE id=?", delivery);
        assertThat(webhookDao.claim(delivery, 0)).as("not due yet").isZero();
        db.update("UPDATE webhook_deliveries SET next_attempt_at=TIMESTAMPADD(SECOND,-1,CURRENT_TIMESTAMP) WHERE id=?", delivery);
        assertThat(webhookDao.claim(delivery, 0)).isEqualTo(1);
        assertThat(webhookDao.claim(delivery, 0)).isZero();
        // The first worker's lease lapses and another worker claims the delivery again.
        db.update("UPDATE webhook_deliveries SET next_attempt_at=TIMESTAMPADD(SECOND,-1,CURRENT_TIMESTAMP) WHERE id=?", delivery);
        webhookDao.requeueStale(MAXIMUM_ATTEMPTS);
        assertThat(webhookDao.claim(delivery, 1)).isEqualTo(1);
        assertThat(webhookDao.delivered(delivery, 1, RESPONSE_OK)).as("the lapsed claim cannot write its result").isZero();
        assertThat(webhookDao.delivered(delivery, 2, RESPONSE_OK)).isEqualTo(1);
    }
}
