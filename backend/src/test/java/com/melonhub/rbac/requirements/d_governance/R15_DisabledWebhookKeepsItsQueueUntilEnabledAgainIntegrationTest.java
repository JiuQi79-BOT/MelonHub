package com.melonhub.rbac.requirements.d_governance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_DisabledWebhookKeepsItsQueueUntilEnabledAgainIntegrationTest extends R15_WebhookDeliveryIntegrationFixture {
    @DisplayName("R15 停用 Webhook 保留投递队列并在重启后继续发送")
    @Test void disabledWebhookKeepsItsQueueUntilEnabledAgain() {
        long id = ((Number) webhooks.create(a1, ENABLED_HOOK, ACTOR).get("id")).longValue();
        webhooks.emitAll(ROLE_EVENT, Map.of("userId", u1, "externalId", external));
        webhooks.update(id, DISABLED_HOOK, ACTOR);
        webhooks.deliverNow();
        Map<String, Object> queued = db.queryForMap("SELECT status,attempts FROM webhook_deliveries WHERE webhook_id=?", id);
        assertThat(queued.get("status")).isEqualTo("PENDING");
        assertThat(((Number) queued.get("attempts")).intValue()).isZero();
        webhooks.update(id, ENABLED_HOOK, ACTOR);
        webhooks.deliverNow();
        assertThat(db.queryForObject("SELECT attempts FROM webhook_deliveries WHERE webhook_id=?", Integer.class, id)).isEqualTo(1);
    }
}
