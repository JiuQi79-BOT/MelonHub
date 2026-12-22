package com.melonhub.rbac.requirements.d_governance;

import com.melonhub.rbac.dto.Requests.Webhook;
import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R15 独立用例。 */
class R15_RevokingUserSessionsPublishesTheNewEventToMatchingSubscriptionsIntegrationTest extends R15_WebhookDeliveryIntegrationFixture {
    @Test
    void revokingUserSessionsPublishesTheNewEventToMatchingSubscriptions() {
        long hook = requestId(webhooks.create(a1, new Requests.Webhook("强制下线", "http://127.0.0.1:1/hook",
                null, List.of("user.sessions.revoked"), true), ACTOR));
        r.revokeUserSessions(u1, ACTOR, null);
        assertThat(db.queryForList("SELECT event_type FROM webhook_deliveries WHERE webhook_id=?", String.class, hook))
                .containsExactly("user.sessions.revoked");
    }
}
