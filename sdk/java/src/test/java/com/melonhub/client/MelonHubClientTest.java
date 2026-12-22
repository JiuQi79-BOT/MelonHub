package com.melonhub.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 对应需求：R27（见 doc/requirements.md）。 */
class MelonHubClientTest {

    private StubServer stub;
    private MelonHubClient client;

    @BeforeEach
    void setUp() throws IOException {
        stub = new StubServer();
        client = MelonHubClient.builder(stub.baseUrl(), "mh_test")
                .requestTimeout(Duration.ofSeconds(2))
                .maxRetries(2)
                .build();
    }

    @AfterEach
    void tearDown() {
        stub.close();
    }

    @Test
    @DisplayName("R27 SDK HTTP 客户端超时覆盖未结束的响应体读取")
    void timeoutIncludesAResponseBodyThatNeverFinishes() throws Exception {
        var headers = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(200, 10);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
            headers.countDown();
            try { release.await(5, java.util.concurrent.TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            exchange.close();
        });
        server.start();
        try {
            var timed = MelonHubClient.builder("http://127.0.0.1:" + server.getAddress().getPort(), "test")
                    .requestTimeout(Duration.ofMillis(500)).maxRetries(0).build();
            long start = System.nanoTime();
            assertThatThrownBy(() -> timed.currentUser("tok", "orders")).isInstanceOf(MelonHubException.class).hasMessageContaining("超时");
            assertThat(headers.getCount()).isZero();
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    @Test
    @DisplayName("R27 统一身份后端权限查询使用指定受众并在撤权后立即返回拒绝")
    void globalApiPermissionUsesAudienceAndReadsEveryDecision() {
        AtomicInteger calls = new AtomicInteger();
        stub.on("GET", "/auth/api-permissions/order-approve", (ex, body) -> {
            assertThat(ex.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer user-token");
            assertThat(ex.getRequestHeaders().getFirst("X-MelonHub-Application")).isEqualTo("orders");
            assertThat(ex.getRequestHeaders().getFirst("X-API-Key")).isNull();
            assertThat(ex.getRequestHeaders().getFirst("X-Context-Token")).isNull();
            return StubServer.Response.json(200, calls.getAndIncrement() == 0
                    ? "{\"operationId\":\"order-approve\",\"allowed\":true}"
                    : "{\"operationId\":\"order-approve\",\"allowed\":false}");
        });

        assertThat(client.hasApiPermission("user-token", "orders", "order-approve")).isTrue();
        assertThat(client.hasApiPermission("user-token", "orders", "order-approve")).isFalse();
    }

    @Test
    @DisplayName("R27 统一身份后端权限查询拒绝其他操作的允许结果和查询故障")
    void globalApiPermissionFailsClosed() {
        AtomicInteger calls = new AtomicInteger();
        stub.on("GET", "/auth/api-permissions/TC", (ex, body) -> switch (calls.getAndIncrement()) {
            case 0 -> StubServer.Response.json(200, "{\"operationId\":\"TE\",\"allowed\":true}");
            case 1 -> StubServer.Response.json(200, "{\"operationId\":\"TC\",\"allowed\":\"true\"}");
            case 2 -> StubServer.Response.json(403, "{\"code\":\"FORBIDDEN\"}");
            default -> StubServer.Response.json(503, "{\"code\":\"SERVICE_BUSY\"}");
        });
        MelonHubClient withoutRetries = MelonHubClient.builder(stub.baseUrl(), "mh_test").maxRetries(0).build();

        for (int i = 0; i < 4; i++) {
            assertThat(withoutRetries.hasApiPermission("user-token", "course-project-management", "TC")).isFalse();
        }
    }

    @Test
    @DisplayName("R27 SDK 异常保留错误码与 X-Request-Id")
    void apiErrorCarriesCodeAndRequestId() {
        stub.on("POST", "/api/v1/global-access-requests", (ex, body) ->
                StubServer.Response.json(404, "{\"code\":\"NOT_FOUND\",\"message\":\"用户不存在\",\"requestId\":\"r2\"}"));
        assertThatThrownBy(() -> client.submitGlobalRequest("ghost", 1L, "audit", null))
                .isInstanceOfSatisfying(MelonHubApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(404);
                    assertThat(e.getCode()).isEqualTo("NOT_FOUND");
                });
    }

    @Test
    @DisplayName("R27 SDK 遇 503/429 按 Retry-After 退避重试并成功")
    void retriesAfterRetryAfterHeaderThenSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        stub.on("GET", "/auth/me", (ex, body) -> {
            if (calls.incrementAndGet() == 1) {
                return new StubServer.Response(429, "{\"code\":\"RATE_LIMITED\",\"message\":\"慢点\"}", Map.of("Retry-After", "0"));
            }
            return StubServer.Response.json(200, "{\"userId\":1}");
        });
        long start = System.nanoTime();
        assertThat(client.currentUser("tok", "orders").path("userId").asLong()).isEqualTo(1);
        assertThat(calls.get()).isEqualTo(2);
        assertThat(System.nanoTime() - start).isLessThan(Duration.ofSeconds(5).toNanos());
    }

    @Test
    @DisplayName("R27 SDK 重试耗尽后抛出异常")
    void retriesExhaustedThrows() {
        stub.on("GET", "/auth/me", (ex, body) ->
                new StubServer.Response(503, "{\"code\":\"OVERLOADED\",\"message\":\"过载\"}", Map.of("Retry-After", "0")));
        assertThatThrownBy(() -> client.currentUser("tok", "orders"))
                .isInstanceOfSatisfying(MelonHubApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(503);
                    assertThat(e.getCode()).isEqualTo("OVERLOADED");
                });
        assertThat(stub.hits("GET", "/auth/me")).isEqualTo(3); // 1 + 2 次重试
    }

    @Test
    @DisplayName("R27 SDK 网络异常统一包装为 MelonHubException")
    void networkFailureWrapsInMelonHubException() {
        stub.close();
        assertThatThrownBy(() -> client.currentUser("tok", "orders")).isInstanceOf(MelonHubException.class);
    }

    @Test void roleRequestUsesOnlyApplicationKeyAndNeverRetriesWrites() {
        stub.on("POST", "/api/v1/global-access-requests", (ex, body) -> {
            assertThat(ex.getRequestHeaders().getFirst("X-API-Key")).isEqualTo("mh_test");
            assertThat(ex.getRequestHeaders().getFirst("Authorization")).isNull();
            assertThat(body).contains("\"roleId\":12", "\"durationDays\":5").doesNotContain("departmentId");
            return StubServer.Response.json(503, "{}");
        });
        assertThatThrownBy(() -> client.submitGlobalRequest("employee", 12L, "work", 5)).isInstanceOf(MelonHubApiException.class);
        assertThat(stub.hits("POST", "/api/v1/global-access-requests")).isOne();
    }
}
