package com.melonhub.rbac.requirements.d_governance;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R15（见 doc/requirements.md）。 */
class R15_WebhookDeliveryIntegrationTest extends GovernanceIntegrationSupport {
    private static final String LOOPBACK = "127.0.0.1", PATH = "/hook", UNAVAILABLE = "http://127.0.0.1:1/hook";
    private static final String SECRET = "wh-test-secret-0123456789", ROLE_EVENT = "user.roles.changed", SESSION_EVENT = "user.sessions.revoked";
    private static final String ACCEPTED_HOOK = "测试钩子", UNAVAILABLE_HOOK = "不可用钩子", PAUSED_HOOK = "停用钩子";
    private static final String LEASE_HOOK = "认领", SESSION_HOOK = "强制下线";
    private static final String SIGNATURE_HEADER = "MelonHub-Signature", EVENT_HEADER = "MelonHub-Event";
    private static final int RESPONSE_OK = 200, WAIT_SECONDS = 5, MAXIMUM_ATTEMPTS = 8;
    private static final Requests.Webhook UNREACHABLE_HOOK = new Requests.Webhook(UNAVAILABLE_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), true);
    private static final Requests.Webhook ENABLED_HOOK = new Requests.Webhook(PAUSED_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), true);
    private static final Requests.Webhook DISABLED_HOOK = new Requests.Webhook(PAUSED_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), false);
    private static final Requests.Webhook STALE_HOOK = new Requests.Webhook(LEASE_HOOK, UNAVAILABLE, null, List.of(ROLE_EVENT), true);
    private static final Requests.Webhook SIGNOUT_HOOK = new Requests.Webhook(SESSION_HOOK, UNAVAILABLE, null, List.of(SESSION_EVENT), true);

    @DisplayName("R15 Webhook 投递带 HMAC 签名且失败后按退避重排")
    @Test void webhookDeliveryIsSignedAndFailuresAreRescheduled() throws Exception {
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> signature = new AtomicReference<String>();
        AtomicReference<String> body = new AtomicReference<String>();
        AtomicReference<String> event = new AtomicReference<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress(LOOPBACK, 0), 0);
        server.createContext(PATH, exchange -> {
            signature.set(exchange.getRequestHeaders().getFirst(SIGNATURE_HEADER));
            event.set(exchange.getRequestHeaders().getFirst(EVENT_HEADER));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(RESPONSE_OK, 0);
            exchange.close();
            received.countDown();
        });
        server.start();
        try {
            webhooks.create(a1, new Requests.Webhook(ACCEPTED_HOOK, "http://" + LOOPBACK + ":" + server.getAddress().getPort() + PATH,
                    SECRET, List.of(ROLE_EVENT), true), ACTOR);
            webhooks.emitAll(ROLE_EVENT, Map.of("userId", u1, "externalId", external));
            webhooks.deliverNow();
            assertThat(received.await(WAIT_SECONDS, TimeUnit.SECONDS)).as("webhook delivered").isTrue();
            assertThat(event.get()).isEqualTo(ROLE_EVENT);
            String[] parts = signature.get().split(",");
            String timestamp = parts[0].substring(2);
            assertThat(parts[1].substring(3)).isEqualTo(WebhookUseCase.hmacSha256(SECRET, timestamp + "." + body.get()));
            assertThat(mapper.readTree(body.get()).path("data").path("externalId").asText()).isEqualTo(external);
            Long deliveries = db.queryForObject("SELECT COUNT(*) FROM webhook_deliveries WHERE status='DELIVERED'", Long.class);
            assertThat(deliveries).isEqualTo(1);
        } finally {
            server.stop(0);
        }
        // A dead endpoint stays PENDING with backoff instead of being lost.
        webhooks.create(a1, UNREACHABLE_HOOK, ACTOR);
        webhooks.emitAll(ROLE_EVENT, Map.of("userId", u1, "externalId", external));
        webhooks.deliverNow();
        Map<String, Object> row = db.queryForMap("SELECT status,attempts,last_error FROM webhook_deliveries ORDER BY id DESC LIMIT 1");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(((Number) row.get("attempts")).intValue()).isEqualTo(1);
        assertThat((String) row.get("last_error")).isNotBlank();
    }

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


    @Test void revokingUserSessionsPublishesTheNewEventToMatchingSubscriptions() {
        long hook = requestId(webhooks.create(a1, SIGNOUT_HOOK, ACTOR));
        r.revokeUserSessions(u1, ACTOR, null);
        assertThat(db.queryForList("SELECT event_type FROM webhook_deliveries WHERE webhook_id=?", String.class, hook))
                .containsExactly(SESSION_EVENT);
    }
}
