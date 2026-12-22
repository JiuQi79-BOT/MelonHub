package com.melonhub.rbac.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.exception.ApiErrors;
import com.melonhub.rbac.service.port.common.Authorizer;
import com.melonhub.rbac.service.port.error.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

/** 建立 HTTP 请求追踪上下文、安全响应头和登录限流，不负责 API 认证。 */
@Component
public final class ApiRequestContextFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(ApiRequestContextFilter.class);

    private final ObjectMapper json;
    private final GlobalRateLimiter global;
    private final int loginsPerMinute;
    private final boolean unifiedConsoleEnabled;

    public ApiRequestContextFilter(
            ObjectMapper json,
            GlobalRateLimiter global,
            @Value("${melonhub.rate-limit.login-per-minute:10}") int loginsPerMinute,
            @Value("${melonhub.identity.unified-console-enabled:false}") boolean unifiedConsoleEnabled) {
        this.json = json;
        this.global = global;
        this.loginsPerMinute = loginsPerMinute;
        this.unifiedConsoleEnabled = unifiedConsoleEnabled;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        long start = System.nanoTime();
        String requestId = setResponseHeaders(request, response);
        MDC.put("requestId", requestId);
        boolean completed = false;
        try {
            try {
                enforceLoginPolicy(request);
            } catch (ApiException failure) {
                reject(response, failure);
                completed = true;
                return;
            }
            chain.doFilter(request, response);
            completed = true;
        } finally {
            try {
                logCompletion(request, requestId, completed ? response.getStatus() : 500, start);
            } finally {
                MDC.remove("actorId");
                MDC.remove("requestId");
            }
        }
    }

    private void enforceLoginPolicy(HttpServletRequest request) {
        String path = request.getRequestURI();
        Authorizer.path(path);
        if (unifiedConsoleEnabled && (path.startsWith("/api/admin/accounts")
                || path.equals("/api/admin/admin-functions") || path.startsWith("/api/admin/admin-roles")
                || path.equals("/api/auth/login") || path.equals("/api/auth/me")
                || path.equals("/api/auth/logout") || path.equals("/api/auth/password")
                || path.startsWith("/api/auth/mfa/"))) {
            throw new ApiException(HttpStatus.GONE, "LEGACY_ADMIN_AUTH_RETIRED",
                    "旧管理员登录和账号接口已停用，请使用统一身份控制台");
        }
        if (ApiRequestAuthenticationProvider.loginPath(path) && !global.tryAcquire(
                "login", String.valueOf(request.getRemoteAddr()), loginsPerMinute, 60)) {
            throw ApiException.rateLimited("登录尝试过多，请稍后重试");
        }
    }

    private void logCompletion(HttpServletRequest request, String requestId, int status, long start) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (!(pattern instanceof String route) || route.equals("/api/health")
                || !(route.startsWith("/api/") || route.startsWith("/auth/"))) {
            return;
        }
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        log.info("HTTP requestId={} method={} route={} status={} durationMs={}",
                requestId, request.getMethod(), route, status, durationMs);
    }

    void rejectInvalidRequest(
            HttpServletRequest request,
            HttpServletResponse response,
            org.springframework.security.web.firewall.RequestRejectedException failure) throws IOException {
        String requestId = setResponseHeaders(request, response);
        MDC.put("requestId", requestId);
        try {
            reject(response, new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "请求路径格式不正确"));
        } finally {
            MDC.remove("requestId");
        }
    }

    void rejectAuthentication(HttpServletRequest request, HttpServletResponse response, Exception failure)
            throws IOException {
        ApiException error = failure instanceof ApiAuthenticationException apiFailure
                ? apiFailure.failure()
                : ApiException.unauthorized();
        reject(response, error);
    }

    private static String setResponseHeaders(HttpServletRequest request, HttpServletResponse response) {
        String requestId = Authorizer.requestId(request.getHeader("X-Request-Id"));
        response.setHeader("X-Request-Id", requestId);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
        response.setHeader("Cache-Control", "no-store");
        return requestId;
    }

    private void reject(HttpServletResponse response, ApiException error) throws IOException {
        response.setStatus(error.status().value());
        if (error.retryAfterSeconds() != null) {
            response.setHeader("Retry-After", String.valueOf(error.retryAfterSeconds()));
        }
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getWriter(), ApiErrors.body(error.code(), error.getMessage()));
    }

}
