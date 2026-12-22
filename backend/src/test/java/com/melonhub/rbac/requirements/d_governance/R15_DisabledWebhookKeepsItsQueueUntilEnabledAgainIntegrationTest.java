package com.melonhub.rbac.requirements.d_governance;

import com.melonhub.rbac.dto.Requests.Webhook;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R15 独立用例。 */
class R15_DisabledWebhookKeepsItsQueueUntilEnabledAgainIntegrationTest extends R15_WebhookDeliveryIntegrationFixture {
    @DisplayName("R15 停用 Webhook 保留投递队列并在重启后继续发送")
    @Test
    void disabledWebhookKeepsItsQueueUntilEnabledAgain() {
        Webhook hook = new Requests.Webhook("停用钩子", "http://127.0.0.1:1/hook", null, List.of("user.roles.changed"), true);
        long id = ((Number) webhooks.create(a1, hook, ACTOR).get("id")).longValue();
        webhooks.emitAll("user.roles.changed", Map.of("userId", u1, "externalId", external));
        webhooks.update(id, new Requests.Webhook(hook.name(), hook.url(), null, hook.events(), false), ACTOR);
        webhooks.deliverNow();
        Map<String, Object> queued = db.queryForMap("SELECT status,attempts FROM webhook_deliveries WHERE webhook_id=?", id);
        assertThat(queued.get("status")).isEqualTo("PENDING");
        assertThat(((Number) queued.get("attempts")).intValue()).isZero();
        webhooks.update(id, hook, ACTOR);
        webhooks.deliverNow();
        assertThat(db.queryForObject("SELECT attempts FROM webhook_deliveries WHERE webhook_id=?", Integer.class, id)).isEqualTo(1);
    }
}
