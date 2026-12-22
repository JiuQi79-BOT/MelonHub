package com.melonhub.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 对应需求：R27（见 doc/requirements.md）。 */
class MelonHubClientTest {
    private static final String LOOPBACK = "127.0.0.1";
    private static final String GET = "GET";
    private static final String POST = "POST";
    private static final String CURRENT_USER = "/auth/me";
    private static final String API_PERMISSIONS = "/auth/api-permissions/";
    private static final String REQUESTS = "/api/v1/global-access-requests";
    private static final String TOKEN = "user-token";
    private static final String KEY = "mh_test";
    private static final String APP = "orders";
    private static final String OPERATION = "order-approve";
    private static final String EXTERNAL_ID = "employee";
    private static final String REASON = "申请示例";
    private static final long ROLE_ID = 12L;
    private static final String REQUEST_ID = "request-sdk-1";
    private static final String PROFILE = """
            {"subject":"employee","no":"employee","name":"示例用户","roles":["orders.reader"],"permissions":["order.read"]}
            """;
    private static final String PENDING = """
            {"id":1,"status":"PENDING"}
            """;
    private static final Duration NORMAL_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration BODY_TIMEOUT = Duration.ofSeconds(1);
    private static final Duration TIMEOUT_BUDGET = Duration.ofSeconds(4);
    private static final int RETRIES = 2;
    private static final Map<String, String> NO_RETRY_WAIT = Map.of("Retry-After", "0");
    private static final List<String> VALID_OPERATIONS = List.of("A", "A" + "b".repeat(99), "@test.prepare_1-2");
    private static final List<String> INVALID_READ_BODIES = List.of("", "{", "null", "[]", "\"profile\"");
    private static final List<Integer> WRITE_DURATIONS = java.util.Arrays.asList(null, 1, 3650);
    private static final List<Integer> INVALID_WRITE_DURATIONS = List.of(0, 3651);
    private static final List<String> ABSENT_KEYS = java.util.Arrays.asList(null, "", " ");
    private static final ObjectMapper JSON = new ObjectMapper();

    private record DecisionInput(String token, String app, String operation) { }
    private record DecisionResponse(int status, String body) { }
    private record ReadFailure(int status, String body, String code, String message, String requestId) { }

    private static Stream<DecisionInput> invalidDecisionInputs() {
        return Stream.of(
                new DecisionInput(null, APP, OPERATION),
                new DecisionInput(" ", APP, OPERATION),
                new DecisionInput(TOKEN, null, OPERATION),
                new DecisionInput(TOKEN, "", OPERATION),
                new DecisionInput(TOKEN, APP, null),
                new DecisionInput(TOKEN, APP, ""),
                new DecisionInput(TOKEN, APP, "a".repeat(101)),
                new DecisionInput(TOKEN, APP, ".read"),
                new DecisionInput(TOKEN, APP, "read / list")
        );
    }

    private static Stream<DecisionResponse> deniedDecisionResponses() {
        return Stream.of(
                new DecisionResponse(200, "{\"operationId\":\"other\",\"allowed\":true}"),
                new DecisionResponse(200, "{\"operationId\":\"order-approve\",\"allowed\":\"true\"}"),
                new DecisionResponse(200, "{\"operationId\":\"order-approve\",\"allowed\":1}"),
                new DecisionResponse(200, "{\"operationId\":\"order-approve\"}"),
                new DecisionResponse(200, "{\"allowed\":true}"),
                new DecisionResponse(200, "{}"),
                new DecisionResponse(200, "[{\"operationId\":\"order-approve\",\"allowed\":true}]"),
                new DecisionResponse(200, "null"),
                new DecisionResponse(200, "{"),
                new DecisionResponse(204, ""),
                new DecisionResponse(401, "{\"code\":\"UNAUTHORIZED\"}"),
                new DecisionResponse(403, "{\"code\":\"FORBIDDEN\"}"),
                new DecisionResponse(404, "{\"code\":\"NOT_FOUND\"}"),
                new DecisionResponse(429, "{\"code\":\"RATE_LIMITED\"}"),
                new DecisionResponse(503, "{\"code\":\"SERVICE_BUSY\"}")
        );
    }

    private static Stream<ReadFailure> identityFailures() {
        return Stream.of(
                new ReadFailure(400, "{\"code\":\"APPLICATION_REQUIRED\",\"message\":\"请选择应用\",\"requestId\":\"request-sdk-1\"}",
                        "APPLICATION_REQUIRED", "请选择应用", REQUEST_ID),
                new ReadFailure(401, "{\"code\":\"UNAUTHORIZED\",\"message\":\"请登录\"}", "UNAUTHORIZED", "请登录", null),
                new ReadFailure(403, "{\"code\":\"FORBIDDEN\",\"message\":\"无应用访问权限\"}", "FORBIDDEN", "无应用访问权限", null),
                new ReadFailure(404, "找不到", null, "找不到", null),
                new ReadFailure(500, "", null, "HTTP 500", null)
        );
    }

    private StubServer stub;
    private MelonHubClient client;

    @BeforeEach
    void setUp() throws IOException {
        stub = new StubServer();
        client = newClient(KEY, RETRIES);
    }

    @AfterEach
    void tearDown() {
        stub.close();
    }

    @Test
    void currentUserReadsProfileAndPermissionFieldsWithOnlyIdentityCredentials() {
        var request = new AtomicReference<Map<String, List<String>>>();
        stub.on(GET, CURRENT_USER, (exchange, body) -> {
            request.set(Map.copyOf(new java.util.TreeMap<>(exchange.getRequestHeaders())));
            return StubServer.Response.json(200, PROFILE);
        });

        var profile = MelonHubClient.builder(stub.baseUrl() + "/", KEY).build().currentUser(TOKEN, APP);
        assertThat(profile.path("subject").asText()).isEqualTo(EXTERNAL_ID);
        assertThat(profile.path("no").asText()).isEqualTo(EXTERNAL_ID);
        assertThat(profile.path("permissions").get(0).asText()).isEqualTo("order.read");
        assertThat(profile.path("roles").get(0).asText()).isEqualTo("orders.reader");
        assertThat(request.get()).containsEntry("Authorization", List.of("Bearer " + TOKEN))
                .containsEntry("X-melonhub-application", List.of(APP))
                .containsEntry("Accept", List.of("application/json"))
                .doesNotContainKeys("X-api-key", "X-context-token");
        assertThat(stub.hits(GET, CURRENT_USER)).isOne();
    }

    @ParameterizedTest
    @MethodSource("identityFailures")
    void identityErrorsCarryBackendStatusCodeAndRequestIdWithoutRetry(ReadFailure failure) {
        stub.on(GET, CURRENT_USER, (exchange, body) -> StubServer.Response.json(failure.status(), failure.body()));
        assertThatThrownBy(() -> client.currentUser(TOKEN, APP))
                .isInstanceOfSatisfying(MelonHubApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(failure.status());
                    assertThat(ex.getCode()).isEqualTo(failure.code());
                    assertThat(ex.getMessage()).isEqualTo(failure.message());
                    assertThat(ex.getRequestId()).isEqualTo(failure.requestId());
                });
        assertThat(stub.hits(GET, CURRENT_USER)).isOne();
    }

    @Test
    void successfulHttpResponseStillRequiresAJsonObject() {
        for (String body : INVALID_READ_BODIES) {
            stub.on(GET, CURRENT_USER, (exchange, request) -> StubServer.Response.json(200, body));
            assertThatThrownBy(() -> client.currentUser(TOKEN, APP))
                    .isInstanceOf(MelonHubException.class).hasMessageContaining("响应格式错误");
        }
        assertThat(stub.hits(GET, CURRENT_USER)).isEqualTo(INVALID_READ_BODIES.size());
    }

    @Test
    void globalApiPermissionUsesAudienceAndReadsEveryDecision() {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<List<String>> credentials = new AtomicReference<>();
        stub.on(GET, API_PERMISSIONS + OPERATION, (exchange, body) -> {
            var headers = exchange.getRequestHeaders();
            credentials.set(java.util.Arrays.asList(headers.getFirst("Authorization"),
                    headers.getFirst("X-MelonHub-Application"), headers.getFirst("X-API-Key"),
                    headers.getFirst("X-Context-Token")));
            return StubServer.Response.json(200, decision(OPERATION, calls.getAndIncrement() == 0));
        });

        assertThat(client.hasApiPermission(TOKEN, APP, OPERATION)).isTrue();
        assertThat(client.hasApiPermission(TOKEN, APP, OPERATION)).isFalse();
        assertThat(credentials.get()).containsExactly("Bearer " + TOKEN, APP, null, null);
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void operationCodeAcceptsBothLengthBoundariesAndSupportedPunctuation() {
        for (String operation : VALID_OPERATIONS) {
            String path = API_PERMISSIONS + operation;
            stub.on(GET, path, (exchange, body) -> StubServer.Response.json(200, decision(operation, true)));
            assertThat(client.hasApiPermission(TOKEN, APP, operation)).as(operation).isTrue();
            assertThat(stub.hits(GET, path)).isOne();
        }
    }

    @ParameterizedTest
    @MethodSource("invalidDecisionInputs")
    void invalidDecisionInputsDenyBeforeContactingTheServer(DecisionInput input) {
        assertThat(client.hasApiPermission(input.token(), input.app(), input.operation())).isFalse();
        assertThat(stub.totalHits()).isZero();
    }

    @ParameterizedTest
    @MethodSource("deniedDecisionResponses")
    void missingMismatchedOrInvalidDecisionsAndHttpFailuresAlwaysDeny(DecisionResponse decision) {
        stub.on(GET, API_PERMISSIONS + OPERATION, (exchange, request) ->
                new StubServer.Response(decision.status(), decision.body(), NO_RETRY_WAIT));
        assertThat(newClient(KEY, 0).hasApiPermission(TOKEN, APP, OPERATION)).isFalse();
        assertThat(stub.hits(GET, API_PERMISSIONS + OPERATION)).isOne();
    }

    @Test
    void retries429And503InOneReadThenSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        stub.on(GET, CURRENT_USER, (exchange, body) -> switch (calls.getAndIncrement()) {
            case 0 -> new StubServer.Response(429, "{}", NO_RETRY_WAIT);
            case 1 -> new StubServer.Response(503, "{}", NO_RETRY_WAIT);
            default -> StubServer.Response.json(200, PROFILE);
        });
        assertThat(client.currentUser(TOKEN, APP).path("subject").asText()).isEqualTo(EXTERNAL_ID);
        assertThat(calls.get()).isEqualTo(RETRIES + 1);
    }

    @Test
    void exhaustedRetriesPreserveTheLastApiError() {
        stub.on(GET, CURRENT_USER, (exchange, body) ->
                new StubServer.Response(503, "{\"code\":\"OVERLOADED\",\"message\":\"过载\"}", NO_RETRY_WAIT));
        assertThatThrownBy(() -> client.currentUser(TOKEN, APP))
                .isInstanceOfSatisfying(MelonHubApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(503);
                    assertThat(ex.getCode()).isEqualTo("OVERLOADED");
                });
        assertThat(stub.hits(GET, CURRENT_USER)).isEqualTo(RETRIES + 1);
    }

    @Test
    void networkFailureWrapsIdentityLookupAndDeniesPermission() {
        stub.close();
        assertThatThrownBy(() -> client.currentUser(TOKEN, APP)).isInstanceOf(MelonHubException.class);
        assertThat(client.hasApiPermission(TOKEN, APP, OPERATION)).isFalse();
    }

    @Test
    void timeoutIncludesAResponseBodyThatNeverFinishes() throws Exception {
        var headers = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var server = HttpServer.create(new InetSocketAddress(LOOPBACK, 0), 0);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(200, 10);
                exchange.getResponseBody().write('{');
                exchange.getResponseBody().flush();
                headers.countDown();
                release.await(TIMEOUT_BUDGET.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        try {
            var timed = MelonHubClient.builder("http://" + LOOPBACK + ":" + server.getAddress().getPort(), KEY)
                    .requestTimeout(BODY_TIMEOUT).maxRetries(0).build();
            long start = System.nanoTime();
            assertThatThrownBy(() -> timed.currentUser(TOKEN, APP))
                    .isInstanceOf(MelonHubException.class).hasMessageContaining("超时");
            assertThat(timed.hasApiPermission(TOKEN, APP, OPERATION)).isFalse();
            assertThat(headers.getCount()).isZero();
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(TIMEOUT_BUDGET);
        } finally {
            release.countDown();
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void roleRequestUsesOnlyApplicationKeyAndPreservesOptionalDuration() throws Exception {
        var sentBody = new AtomicReference<String>();
        var credentials = new AtomicReference<List<String>>();
        stub.on(POST, REQUESTS, (exchange, body) -> {
            sentBody.set(body);
            var headers = exchange.getRequestHeaders();
            credentials.set(java.util.Arrays.asList(headers.getFirst("X-API-Key"), headers.getFirst("Authorization"),
                    headers.getFirst("X-Context-Token"), headers.getFirst("Content-Type")));
            return StubServer.Response.json(201, PENDING);
        });
        for (Integer duration : WRITE_DURATIONS) {
            var result = client.submitGlobalRequest(EXTERNAL_ID, ROLE_ID, REASON, duration);
            assertThat(result.path("status").asText()).isEqualTo("PENDING");
            var expected = JSON.createObjectNode().put("externalId", EXTERNAL_ID).put("roleId", ROLE_ID).put("reason", REASON);
            if (duration != null) expected.put("durationDays", duration);
            assertThat(JSON.readTree(sentBody.get())).isEqualTo(JSON.readTree(expected.toString()));
            assertThat(credentials.get()).containsExactly(KEY, null, null, "application/json");
        }
        assertThat(stub.hits(POST, REQUESTS)).isEqualTo(WRITE_DURATIONS.size());
    }

    @Test
    void roleRequestRejectsMissingKeyAndNeverRetriesWrites() {
        for (String key : ABSENT_KEYS) {
            assertThatThrownBy(() -> newClient(key, RETRIES).submitGlobalRequest(EXTERNAL_ID, ROLE_ID, REASON, null))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("缺少业务密钥");
        }
        assertThat(stub.totalHits()).isZero();
        stub.on(POST, REQUESTS, (exchange, body) -> new StubServer.Response(503, "{}", NO_RETRY_WAIT));
        assertThatThrownBy(() -> client.submitGlobalRequest(EXTERNAL_ID, ROLE_ID, REASON, null))
                .isInstanceOfSatisfying(MelonHubApiException.class, error -> assertThat(error.getStatus()).isEqualTo(503));
        assertThat(stub.hits(POST, REQUESTS)).isOne();
    }

    @Test
    void roleRequestForwardsOutsideBoundaryDurationsAndPreservesRejection() {
        var sentBody = new AtomicReference<String>();
        stub.on(POST, REQUESTS, (exchange, body) -> {
            sentBody.set(body);
            return StubServer.Response.json(400,
                    "{\"code\":\"VALIDATION_ERROR\",\"message\":\"期限超出范围\",\"requestId\":\"" + REQUEST_ID + "\"}");
        });
        for (Integer duration : INVALID_WRITE_DURATIONS) {
            assertThatThrownBy(() -> client.submitGlobalRequest(EXTERNAL_ID, ROLE_ID, REASON, duration))
                    .isInstanceOfSatisfying(MelonHubApiException.class, error -> {
                        assertThat(error.getStatus()).isEqualTo(400);
                        assertThat(error.getCode()).isEqualTo("VALIDATION_ERROR");
                        assertThat(error.getRequestId()).isEqualTo(REQUEST_ID);
                    });
            assertThat(sentBody.get()).contains("\"durationDays\":" + duration);
        }
        assertThat(stub.hits(POST, REQUESTS)).isEqualTo(INVALID_WRITE_DURATIONS.size());
    }

    private MelonHubClient newClient(String key, int retries) {
        return MelonHubClient.builder(stub.baseUrl(), key).requestTimeout(NORMAL_TIMEOUT).maxRetries(retries).build();
    }

    private static String decision(String operation, boolean allowed) {
        return JSON.createObjectNode().put("operationId", operation).put("allowed", allowed).toString();
    }
}
