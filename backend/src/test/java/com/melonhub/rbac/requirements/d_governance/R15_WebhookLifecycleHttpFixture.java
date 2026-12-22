package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import java.util.List;

abstract class R15_WebhookLifecycleHttpFixture extends RequirementHttpSupport {
    protected static final String HOOKS = "/webhooks", HOOK = ADMIN + HOOKS, TEST = "/test", DELIVERIES = "/deliveries";
    protected static final String URL = "http://127.0.0.1:1/hook", NEXT_URL = "http://127.0.0.1:1/changed";
    protected static final String ORIGINAL = "会话变更通知", UPDATED = "更新后的通知", OTHER = "独立应用订阅";
    protected static final String TEST_EVENT = "webhook.test", REVOKED = "user.sessions.revoked", DISABLED = "application.disabled";
    protected static final String UNSUPPORTED = "unknown.event", WILDCARD = "*";
    protected static final String MIN_SECRET = "webhook-test-key", MAX_SECRET = "x".repeat(100);
    protected static final String READ_SECRET = "SELECT secret FROM webhooks WHERE id=?";
    protected static final String COUNT_DELIVERIES = "SELECT COUNT(*) FROM webhook_deliveries WHERE webhook_id=?";
    protected static final Requests.Webhook DEFAULT = new Requests.Webhook(ORIGINAL, URL, null, List.of(REVOKED), null);
    protected static final Requests.Webhook INVALID = new Requests.Webhook(ORIGINAL, URL, null, List.of(UNSUPPORTED), true);
    protected static final Requests.Webhook PAUSED = new Requests.Webhook(UPDATED, NEXT_URL, null, List.of(DISABLED), false);
    protected static final Requests.Webhook RESUMED = new Requests.Webhook(UPDATED, NEXT_URL, MAX_SECRET, List.of(DISABLED), true);
    protected static final Requests.Webhook ANY_EVENT = new Requests.Webhook(OTHER, URL, MIN_SECRET, List.of(WILDCARD), true);
    protected static final int BELOW_FIRST_PAGE = 0, FIRST_PAGE = 1, NEXT_PAGE = 2, ABOVE_MAX_SIZE = 201, MAX_SIZE = 200;

    protected String subscriptions(long app) { return APPS + "/" + app + HOOKS; }

    protected boolean secretUnchanged(long id, String expected) {
        return expected.equals(db.queryForObject(READ_SECRET, String.class, id));
    }

    protected void assertDelivery(String path, int count, String expectedEvent) throws Exception {
        JsonNode page = view(path + DELIVERIES);
        assertThat(page.path("total").asInt()).isEqualTo(count);
        for (JsonNode delivery : page.path("items")) {
            assertThat(delivery.path("eventType").asText()).isEqualTo(expectedEvent);
            assertThat(delivery.path("status").asText()).isEqualTo("PENDING");
            assertThat(delivery.path("attempts").asInt()).isZero();
            assertThat(delivery.has("secret")).isFalse();
        }
    }
}
