package com.melonhub.rbac.requirements.d_governance;

import java.util.concurrent.ExecutorService;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

/**
 * Real multi-connection concurrency test (no {@code @Transactional}) verifying parallel Webhook dispatch.
 * 对应需求：R15（见 doc/requirements.md）。
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class R15_WebhookConcurrencyIntegrationTest {
    private static final String ACTOR = "race-test";
    private static final String LOOPBACK = "127.0.0.1", PATH = "/slow";
    private static final int DELIVERIES = 3, HTTP_NO_CONTENT = 204, RECEIVE_TIMEOUT_SECONDS = 10;
    private static final long RECEIVER_DELAY_MILLIS = 1500, SCHEDULER_LIMIT_MILLIS = 1000;
    private static final long PERSIST_TIMEOUT_MILLIS = 5000, POLL_MILLIS = 100;
    private static final String APP_NAME = "Race App", APP_CODE = "race-", HOOK_NAME = "慢接收方";
    @Autowired RbacUseCase r;
    @Autowired WebhookUseCase webhooks;
    @Autowired JdbcTemplate db;

    @DisplayName("R15 慢 Webhook 接收端既不阻塞调度线程也不互相阻塞")
    @Test void slowWebhookReceiversNeitherHoldTheSchedulerNorEachOther() throws Exception {
        CountDownLatch received = new CountDownLatch(DELIVERIES);
        ExecutorService receivers = Executors.newFixedThreadPool(DELIVERIES);
        HttpServer server = HttpServer.create(new InetSocketAddress(LOOPBACK, 0), 0);
        server.setExecutor(receivers);
        server.createContext(PATH, exchange -> {
            try { Thread.sleep(RECEIVER_DELAY_MILLIS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(HTTP_NO_CONTENT, -1);
            exchange.close();
            received.countDown();
        });
        server.start();
        long app = -1;
        try {
            String suffix = Credentials.token().substring(0, 12);
            app = ((Number) r.application(new Requests.Application(APP_NAME, APP_CODE + suffix, ""), ACTOR).get("id")).longValue();
            long hook = ((Number) webhooks.create(app, new Requests.Webhook(HOOK_NAME, "http://" + LOOPBACK + ":" + server.getAddress().getPort() + PATH,
                    null, List.of("*"), true), ACTOR).get("id")).longValue();
            for (int i = 0; i < DELIVERIES; i++) webhooks.test(hook, ACTOR);
            long started = System.nanoTime();
            webhooks.scheduledDeliveries();
            long dispatchMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            assertThat(dispatchMillis).as("the scheduler thread only claims and hands over").isLessThan(SCHEDULER_LIMIT_MILLIS);
            assertThat(received.await(RECEIVE_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            long allMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            assertThat(allMillis).as("deliveries run side by side, not one after another").isLessThan(DELIVERIES * RECEIVER_DELAY_MILLIS);
            long deadline = System.currentTimeMillis() + PERSIST_TIMEOUT_MILLIS;
            long delivered = 0;
            while (System.currentTimeMillis() < deadline) {
                delivered = db.queryForObject("SELECT COUNT(*) FROM webhook_deliveries WHERE webhook_id=? AND status='DELIVERED'", Long.class, hook);
                if (delivered == DELIVERIES) break;
                Thread.sleep(POLL_MILLIS);
            }
            assertThat(delivered).isEqualTo(DELIVERIES);
        } finally {
            server.stop(0);
            receivers.shutdownNow();
            if (app > 0) db.update("DELETE FROM applications WHERE id=?", app);
            db.update("DELETE FROM audit_events WHERE actor=? OR application_id=?", ACTOR, app);
        }
    }
}
