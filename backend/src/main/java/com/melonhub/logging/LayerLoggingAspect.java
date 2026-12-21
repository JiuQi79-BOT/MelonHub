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

    public LayerLoggingAspect(AuditLogPort logs, @Qualifier("auditLogExecutor") Executor executor) {
        this.logs = logs;
        this.executor = executor;
    }

    @Around("within(com.melonhub.rbac.controller..*) || "
            + "(within(com.melonhub.rbac.service..*) && !within(com.melonhub.rbac.service..domain..*)) || within(com.melonhub.rbac.dao..*) || "
            + "within(com.melonhub.rbac.repository..*)")
    public Object record(ProceedingJoinPoint joinPoint) throws Throwable {
        long started = System.nanoTime();
        Throwable failure = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            failure = throwable;
            throw throwable;
        } finally {
            org.aspectj.lang.Signature signature = joinPoint.getSignature();
            AuditLogEntry entry = new AuditLogEntry(Instant.now(), failure == null ? "INFO" : "ERROR",
                    layer(signature.getDeclaringTypeName()), signature.getDeclaringType().getSimpleName(),
                    signature.getName(), (System.nanoTime() - started) / 1_000_000,
                    failure == null ? null : failure.getClass().getName(), MDC.get("requestId"), actorId(),
                    signature.getName(), null, null, failure == null ? "OK" : failure.getClass().getSimpleName());
            try {
                executor.execute(() -> write(entry));
            } catch (RejectedExecutionException rejected) {
                warn(entry, rejected);
            }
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
