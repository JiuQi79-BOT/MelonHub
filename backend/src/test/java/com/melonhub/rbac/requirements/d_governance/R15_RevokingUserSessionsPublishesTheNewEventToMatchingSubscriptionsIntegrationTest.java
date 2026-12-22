package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class R15_RevokingUserSessionsPublishesTheNewEventToMatchingSubscriptionsIntegrationTest extends R15_WebhookDeliveryIntegrationFixture {
    @Test void revokingUserSessionsPublishesTheNewEventToMatchingSubscriptions() {
        long hook = requestId(webhooks.create(a1, SIGNOUT_HOOK, ACTOR));
        r.revokeUserSessions(u1, ACTOR, null);
        assertThat(db.queryForList("SELECT event_type FROM webhook_deliveries WHERE webhook_id=?", String.class, hook))
                .containsExactly(SESSION_EVENT);
    }
}
