package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_ConcreteAndWildcardSubscriptionsOnlyReceiveApplicableEventsHttpTest extends R15_WebhookLifecycleHttpFixture {
    @DisplayName("R15 会话下线事件按订阅筛选，应用事件只发送给来源应用")
    @Test void concreteAndWildcardSubscriptionsOnlyReceiveApplicableEvents() throws Exception {
        long sessions = create(subscriptions(a1), DEFAULT, OK);
        long local = create(subscriptions(a1), RESUMED, OK);
        JsonNode other = call(post(subscriptions(a2)), ANY_EVENT, OK);
        long wildcard = other.path("id").asLong();
        assertThat(other.path("secret").asText().equals(MIN_SECRET)).isTrue();

        call(delete(USERS + "/" + user + "/sessions"), null, OK);
        assertDelivery(HOOK + "/" + sessions, 1, REVOKED);
        assertDelivery(HOOK + "/" + wildcard, 1, REVOKED);
        assertThat(view(HOOK + "/" + local + DELIVERIES).path("total").asInt()).isZero();

        call(patch(APPS + "/" + a1 + "/status"), new Requests.Enabled(false), OK);
        assertDelivery(HOOK + "/" + local, 1, DISABLED);
        assertDelivery(HOOK + "/" + sessions, 1, REVOKED);
        assertDelivery(HOOK + "/" + wildcard, 1, REVOKED);
    }
}
