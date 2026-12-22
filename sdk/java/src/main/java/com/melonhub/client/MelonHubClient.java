package com.melonhub.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/** 统一登录、授权决策和全局角色申请。只重试幂等的读取。 */
public class MelonHubClient {

    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(5);
    private static final int DEFAULT_MAX_RETRIES = 2;
    private static final Pattern OPERATION_ID = Pattern.compile("[a-zA-Z0-9_@-][a-zA-Z0-9._@-]{0,99}");

    private final String baseUrl;
    private final String apiKey;
    private final HttpClient http;
    private final Duration requestTimeout;
    private final int maxRetries;
    private final ObjectMapper mapper = new ObjectMapper();

    public MelonHubClient(String baseUrl, String apiKey) {
        this(builder(baseUrl, apiKey));
    }

    private MelonHubClient(Builder builder) {
        this.baseUrl = stripTrailingSlash(builder.baseUrl);
        this.apiKey = builder.apiKey;
        this.requestTimeout = builder.requestTimeout;
        this.maxRetries = builder.maxRetries;
        this.http = HttpClient.newBuilder().connectTimeout(builder.connectTimeout).build();
    }

    public static Builder builder(String baseUrl, String apiKey) {
        return new Builder(baseUrl, apiKey);
    }

    public JsonNode currentUser(String accessToken, String application) {
        String path = "/auth/me";
        HttpRequest request = request(path).header("Authorization", "Bearer " + accessToken)
                .header("X-MelonHub-Application", application).GET().build();
        return parse(executeWithRetry(request, path));
    }

    /** 仅供受信业务服务调用。角色申请必须经全局审批，不携带用户令牌。 */
    public JsonNode submitGlobalRequest(String externalId, long roleId, String reason, Integer durationDays) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalStateException("缺少业务密钥");
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("externalId", externalId);
        fields.put("roleId", roleId);
        fields.put("reason", reason);
        if (durationDays != null) fields.put("durationDays", durationDays);
        String path = "/api/v1/global-access-requests";
        try {
            HttpRequest request = request(path).header("X-API-Key", apiKey).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(fields))).build();
            return parse(executeWithRetry(request, path));
        } catch (IOException ex) {
            throw new MelonHubException("无法构建角色申请", ex);
        }
    }

    private JsonNode parse(HttpResponse<String> response) {
        try {
            JsonNode value = mapper.readTree(response.body());
            if (value == null || !value.isObject()) throw new IOException("响应必须是对象");
            return value;
        } catch (IOException ex) {
            throw new MelonHubException("响应格式错误", ex);
        }
    }

    /**
     * 用统一身份访问令牌校验目标应用的单个业务操作。每次以服务端当前判定为准，
     * 受众不匹配、响应格式错误、连接失败或超时均拒绝。
     */
    public boolean hasApiPermission(String accessToken, String application, String operationId) {
        if (accessToken == null || accessToken.isBlank() || application == null || application.isBlank()
                || operationId == null || !OPERATION_ID.matcher(operationId).matches()) return false;
        String path = "/auth/api-permissions/" + operationId;
        try {
            HttpRequest request = request(path)
                    .header("Authorization", "Bearer " + accessToken)
                    .header("X-MelonHub-Application", application)
                    .GET().build();
            JsonNode decision = mapper.readTree(executeWithRetry(request, path).body());
            if (decision == null || !operationId.equals(textOrNull(decision, "operationId"))) return false;
            JsonNode allowed = decision.path("allowed");
            return allowed.isBoolean() && allowed.booleanValue();
        } catch (IOException | IllegalArgumentException | MelonHubException | MelonHubApiException denied) {
            return false;
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder().uri(URI.create(baseUrl + path))
                .timeout(requestTimeout).header("Accept", "application/json");
    }

    private HttpResponse<String> executeWithRetry(HttpRequest request, String path) {
        int attempt = 0;
        while (true) {
            HttpResponse<String> response = executeOnce(request, path);
            int status = response.statusCode();
            if ((status == 429 || status == 503) && "GET".equals(request.method()) && attempt < maxRetries) {
                sleep(retryAfterMillis(response));
                attempt++;
                continue;
            }
            if (status < 200 || status >= 300) {
                throw toException(status, response.body());
            }
            return response;
        }
    }

    private HttpResponse<String> executeOnce(HttpRequest request, String path) {
        String method = request.method();
        try {
            var response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            try {
                return response.get(requestTimeout.toMillis(), TimeUnit.MILLISECONDS);
            } finally {
                response.cancel(true);
            }
        } catch (TimeoutException e) {
            throw new MelonHubException("请求超时: " + method + " " + path, e);
        } catch (ExecutionException e) {
            throw new MelonHubException("请求失败: " + method + " " + path, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MelonHubException("请求被中断: " + method + " " + path, e);
        }
    }

    private MelonHubApiException toException(int status, String responseBody) {
        String code = null;
        String message = null;
        String requestId = null;
        try {
            JsonNode node = mapper.readTree(responseBody);
            code = textOrNull(node, "code");
            message = textOrNull(node, "message");
            requestId = textOrNull(node, "requestId");
        } catch (IOException ignored) {
            // 非 JSON 错误体，保留原文作为 message
        }
        if (message == null) {
            message = responseBody == null || responseBody.isBlank() ? "HTTP " + status : responseBody;
        }
        return new MelonHubApiException(status, code, message, requestId);
    }

    private static long retryAfterMillis(HttpResponse<String> response) {
        String header = response.headers().firstValue("Retry-After").orElse(null);
        if (header != null) {
            try {
                return Math.max(0, Long.parseLong(header.trim())) * 1000L;
            } catch (NumberFormatException ignored) {
                // Retry-After 只约定秒数，无法解析时按 1 秒退避
            }
        }
        return 1000L;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MelonHubException("退避等待被中断", e);
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        return v != null && v.isTextual() ? v.asText() : null;
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** 全参构建器。 */
    public static final class Builder {
        private final String baseUrl;
        private final String apiKey;
        private Duration connectTimeout = DEFAULT_CONNECT_TIMEOUT;
        private Duration requestTimeout = DEFAULT_REQUEST_TIMEOUT;
        private int maxRetries = DEFAULT_MAX_RETRIES;

        private Builder(String baseUrl, String apiKey) {
            this.baseUrl = baseUrl;
            this.apiKey = apiKey;
        }

        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
            return this;
        }

        public Builder requestTimeout(Duration requestTimeout) {
            this.requestTimeout = requestTimeout;
            return this;
        }

        public Builder maxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
            return this;
        }

        public MelonHubClient build() {
            return new MelonHubClient(this);
        }
    }
}
