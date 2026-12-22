package com.melonhub.logging;

import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;

/** 统一记录 controller、service 和 infrastructure 层的调用摘要。 */
@Aspect
public class LayerLoggingAspect {
    private static final Logger log = LoggerFactory.getLogger(LayerLoggingAspect.class);
    private final AuditLogPort logs;
    private final Executor executor;

    /** 异步实现负责在请求完成时写入状态，未接管的普通返回值由切面同步处理。 */
    @FunctionalInterface
    public interface AsyncResult {
        Optional<Object> observe(Object value, String requestId, String route, Completion completion);
    }

    @FunctionalInterface
    public interface Completion {
        void complete(String requestId, String route, Throwable error);
    }

    private final Optional<AsyncResult> asyncResult;

    public LayerLoggingAspect(AuditLogPort logs, @Qualifier("auditLogExecutor") Executor executor,
                              Optional<AsyncResult> asyncResult) {
        this.asyncResult = asyncResult;
        this.logs = logs;
        this.executor = executor;
    }

    @Around("within(com.melonhub.rbac.controller..*) || "
            + "(within(com.melonhub.rbac.service..*) && !within(com.melonhub.rbac.service..domain..*) && !within(com.melonhub.rbac.service..*Configuration*)) || within(com.melonhub.rbac.dao..*) || "
            + "within(com.melonhub.rbac.repository..*)")
    public Object record(ProceedingJoinPoint joinPoint) throws Throwable {
        long started = System.nanoTime();
        org.aspectj.lang.Signature signature = joinPoint.getSignature();
        String request = MDC.get("requestId");
        Long actor = actorId();
        String route = route();
        Object value;
        try {
            value = joinPoint.proceed();
        } catch (Throwable error) {
            submit(signature, started, request, actor, route, error);
            throw error;
        }
        if (asyncResult.isPresent()) {
            Optional<Object> result = asyncResult.get().observe(value, request, route,
                    (id, path, error) -> submit(signature, started, id, actor, path, error));
            if (result.isPresent()) return result.get();
        }
        submit(signature, started, request, actor, route, null);
        return value;
    }

    /** 只记录路由模板，禁止拼入查询串、请求体或真实对象标识。 */
    private static String route() {
        if (org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
                instanceof org.springframework.web.context.request.ServletRequestAttributes attrs) {
            Object matched = attrs.getRequest().getAttribute(
                    org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            if (matched instanceof String template) return attrs.getRequest().getMethod() + " " + template;
        }
        return null;
    }

    private void submit(org.aspectj.lang.Signature signature, long started, String request, Long actor,
                        String route, Throwable failure) {
        String result = failure == null ? "OK" : failure.getClass().getSimpleName();
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof com.melonhub.rbac.service.port.error.ApiException api) {
                result = api.code();
                break;
            }
        }
        AuditLogEntry entry = new AuditLogEntry(Instant.now(), failure == null ? "INFO" : "ERROR",
                layer(signature.getDeclaringTypeName()), signature.getDeclaringType().getSimpleName(),
                signature.getName(), (System.nanoTime() - started) / 1_000_000,
                failure == null ? null : failure.getClass().getName(), request, actor,
                signature.getName(), route == null ? null : "route", route, result);
        try {
            executor.execute(() -> write(entry));
        } catch (RejectedExecutionException rejected) {
            warn(entry, rejected);
        }
    }

    private void write(AuditLogEntry entry) {
        try {
            logs.record(entry);
        } catch (RuntimeException failure) {
            warn(entry, failure);
        }
    }

    private static void warn(AuditLogEntry entry, RuntimeException failure) {
        log.warn("MongoDB 运行日志写入失败，requestId={}，异常类型={}", entry.requestId(),
                failure.getClass().getSimpleName());
    }

    private static String layer(String className) {
        if (className.contains("controller")) return "controller";
        if (className.contains("infrastructure") || className.contains(".dao.")
                || className.startsWith("com.melonhub.rbac.repository.")) return "infrastructure";
        return "service";
    }

    private static Long actorId() {
        return Optional.ofNullable(MDC.get("actorId")).flatMap(value -> {
            try {
                return Optional.of(Long.valueOf(value));
            } catch (NumberFormatException ignored) {
                return Optional.empty();
            }
        }).orElse(null);
    }
}
