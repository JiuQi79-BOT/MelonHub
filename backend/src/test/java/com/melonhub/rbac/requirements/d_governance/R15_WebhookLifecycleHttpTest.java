package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R15_WebhookLifecycleHttpTest extends RequirementHttpSupport {
    private static final String HOOKS = "/webhooks", HOOK = ADMIN + HOOKS, TEST = "/test", DELIVERIES = "/deliveries";
    private static final String URL = "http://127.0.0.1:1/hook", NEXT_URL = "http://127.0.0.1:1/changed";
    private static final String ORIGINAL = "会话变更通知", UPDATED = "更新后的通知", OTHER = "独立应用订阅";
    private static final String TEST_EVENT = "webhook.test", REVOKED = "user.sessions.revoked", DISABLED = "application.disabled";
    private static final String UNSUPPORTED = "unknown.event", WILDCARD = "*";
    private static final String MIN_SECRET = "webhook-test-key", MAX_SECRET = "x".repeat(100);
    private static final String READ_SECRET = "SELECT secret FROM webhooks WHERE id=?";
    private static final String COUNT_DELIVERIES = "SELECT COUNT(*) FROM webhook_deliveries WHERE webhook_id=?";
    private static final Requests.Webhook DEFAULT = new Requests.Webhook(ORIGINAL, URL, null, List.of(REVOKED), null);
    private static final Requests.Webhook INVALID = new Requests.Webhook(ORIGINAL, URL, null, List.of(UNSUPPORTED), true);
    private static final Requests.Webhook PAUSED = new Requests.Webhook(UPDATED, NEXT_URL, null, List.of(DISABLED), false);
    private static final Requests.Webhook RESUMED = new Requests.Webhook(UPDATED, NEXT_URL, MAX_SECRET, List.of(DISABLED), true);
    private static final Requests.Webhook ANY_EVENT = new Requests.Webhook(OTHER, URL, MIN_SECRET, List.of(WILDCARD), true);
    private static final int BELOW_FIRST_PAGE = 0, FIRST_PAGE = 1, NEXT_PAGE = 2, ABOVE_MAX_SIZE = 201, MAX_SIZE = 200;

    @DisplayName("R15 创建、编辑、停用、恢复、测试投递及删除订阅，签名密钥仅创建时返回")
    @Test void webhookLifecyclePreservesQueuedDeliveriesAndKeepsSecretsPrivate() throws Exception {
        String subscriptions = subscriptions(a1);
        assertThat(view(subscriptions)).isEmpty();
        JsonNode created = call(post(subscriptions), DEFAULT, OK);
        long id = created.required("id").longValue();
        String path = HOOK + "/" + id;
        String originalSecret = created.required("secret").asText();
        assertThat(originalSecret).isNotBlank();
        JsonNode hook = item(subscriptions, id);
        assertThat(hook.path("enabled").asBoolean()).isTrue();
        assertThat(hook.has("secret")).isFalse();
        assertThat(hook.path("events")).isEqualTo(mapper.valueToTree(List.of(REVOKED)));

        call(post(path + TEST), null, OK);
        assertThat(item(subscriptions, id).path("pending").asInt()).isEqualTo(1);
        assertDelivery(path, 1, TEST_EVENT);

        JsonNode update = call(put(path), PAUSED, OK);
        assertThat(update.has("secret")).isFalse();
        hook = item(subscriptions, id);
        assertThat(hook.path("name").asText()).isEqualTo(UPDATED);
        assertThat(hook.path("url").asText()).isEqualTo(NEXT_URL);
        assertThat(hook.path("enabled").asBoolean()).isFalse();
        assertThat(secretUnchanged(id, originalSecret)).isTrue();
        call(post(path + TEST), null, CONFLICT);
        call(patch(APPS + "/" + a1 + "/status"), new Requests.Enabled(false), OK);
        assertDelivery(path, 1, TEST_EVENT);

        call(put(path), RESUMED, OK);
        assertThat(secretUnchanged(id, MAX_SECRET)).isTrue();
        assertThat(item(subscriptions, id).path("events")).isEqualTo(mapper.valueToTree(List.of(DISABLED)));
        call(post(path + TEST), null, OK);
        assertDelivery(path, 2, TEST_EVENT);

        JsonNode first = call(get(path + DELIVERIES).param("page", String.valueOf(BELOW_FIRST_PAGE))
                .param("size", "0"), null, OK);
        assertThat(first.path("page").asInt()).isEqualTo(FIRST_PAGE);
        assertThat(first.path("size").asInt()).isEqualTo(1);
        assertThat(first.path("items")).hasSize(1);
        JsonNode next = call(get(path + DELIVERIES).param("page", String.valueOf(NEXT_PAGE)).param("size", "1"), null, OK);
        assertThat(next.path("items")).hasSize(1);
        assertThat(next.path("items").path(0).path("id")).isNotEqualTo(first.path("items").path(0).path("id"));
        assertThat(call(get(path + DELIVERIES).param("size", String.valueOf(ABOVE_MAX_SIZE)), null, OK).path("size").asInt())
                .isEqualTo(MAX_SIZE);

        call(delete(path), null, OK);
        assertThat(view(subscriptions)).isEmpty();
        assertThat(db.queryForObject(COUNT_DELIVERIES, Long.class, id)).isZero();
        call(get(path + DELIVERIES), null, MISSING);
        call(post(path + TEST), null, MISSING);
        call(delete(path), null, MISSING);
        call(put(path), RESUMED, MISSING);
    }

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

    @DisplayName("R15 未知订阅事件拒绝创建和编辑，应用管理员的权限只覆盖指定应用")
    @Test void invalidEventsAndForeignApplicationHooksAreRejected() throws Exception {
        call(post(subscriptions(a1)), INVALID, BAD);
        assertThat(view(subscriptions(a1))).isEmpty();
        long own = create(subscriptions(a1), DEFAULT, OK);
        long other = create(subscriptions(a2), DEFAULT, OK);
        call(put(HOOK + "/" + own), INVALID, BAD);
        assertThat(item(subscriptions(a1), own).path("events")).isEqualTo(mapper.valueToTree(List.of(REVOKED)));

        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        String path = HOOK + "/" + other;
        assertThat(exchange(get(subscriptions(a1)).header("Authorization", scoped), null, OK)).hasSize(1);
        exchange(post(HOOK + "/" + own + TEST).header("Authorization", scoped), null, OK);
        exchange(get(subscriptions(a2)).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(subscriptions(a2)).header("Authorization", scoped), DEFAULT, FORBIDDEN);
        exchange(put(path).header("Authorization", scoped), RESUMED, FORBIDDEN);
        exchange(delete(path).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(path + TEST).header("Authorization", scoped), null, FORBIDDEN);
        exchange(get(path + DELIVERIES).header("Authorization", scoped), null, FORBIDDEN);
        assertThat(view(path + DELIVERIES).path("items")).isEmpty();
    }

    private String subscriptions(long app) { return APPS + "/" + app + HOOKS; }

    private boolean secretUnchanged(long id, String expected) {
        return expected.equals(db.queryForObject(READ_SECRET, String.class, id));
    }

    private void assertDelivery(String path, int count, String expectedEvent) throws Exception {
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
