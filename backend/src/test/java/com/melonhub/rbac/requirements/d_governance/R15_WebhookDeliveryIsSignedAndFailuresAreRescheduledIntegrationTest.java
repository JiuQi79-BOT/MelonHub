package com.melonhub.rbac.requirements.d_governance;

import com.melonhub.rbac.dto.Requests.Webhook;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dto.Requests;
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

/** R15 独立用例。 */
class R15_WebhookDeliveryIsSignedAndFailuresAreRescheduledIntegrationTest extends R15_WebhookDeliveryIntegrationFixture {
    @DisplayName("R15 Webhook 投递带 HMAC 签名且失败后按退避重排")
    @Test
    void webhookDeliveryIsSignedAndFailuresAreRescheduled() throws Exception {
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> signature = new AtomicReference<String>();
        AtomicReference<String> body = new AtomicReference<String>();
        AtomicReference<String> event = new AtomicReference<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", exchange -> {
            signature.set(exchange.getRequestHeaders().getFirst("MelonHub-Signature"));
            event.set(exchange.getRequestHeaders().getFirst("MelonHub-Event"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, 0);
            exchange.close();
            received.countDown();
        });
        server.start();
        try {
            String secret = "wh-test-secret-0123456789";
            webhooks.create(a1, new Requests.Webhook("测试钩子", "http://127.0.0.1:" + server.getAddress().getPort() + "/hook",
                    secret, List.of("user.roles.changed"), true), ACTOR);
            webhooks.emitAll("user.roles.changed", Map.of("userId", u1, "externalId", external));
            webhooks.deliverNow();
            assertThat(received.await(5, TimeUnit.SECONDS)).as("webhook delivered").isTrue();
            assertThat(event.get()).isEqualTo("user.roles.changed");
            String[] parts = signature.get().split(",");
            String timestamp = parts[0].substring(2);
            assertThat(parts[1].substring(3)).isEqualTo(WebhookUseCase.hmacSha256(secret, timestamp + "." + body.get()));
            assertThat(mapper.readTree(body.get()).path("data").path("externalId").asText()).isEqualTo(external);
            Long deliveries = db.queryForObject("SELECT COUNT(*) FROM webhook_deliveries WHERE status='DELIVERED'", Long.class);
            assertThat(deliveries).isEqualTo(1);
        } finally {
            server.stop(0);
        }
        // A dead endpoint stays PENDING with backoff instead of being lost.
        webhooks.create(a1, new Requests.Webhook("不可用钩子", "http://127.0.0.1:1/hook", null, List.of("user.roles.changed"), true), ACTOR);
        webhooks.emitAll("user.roles.changed", Map.of("userId", u1, "externalId", external));
        webhooks.deliverNow();
        Map<String, Object> row = db.queryForMap("SELECT status,attempts,last_error FROM webhook_deliveries ORDER BY id DESC LIMIT 1");
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(((Number) row.get("attempts")).intValue()).isEqualTo(1);
        assertThat((String) row.get("last_error")).isNotBlank();
    }
}
