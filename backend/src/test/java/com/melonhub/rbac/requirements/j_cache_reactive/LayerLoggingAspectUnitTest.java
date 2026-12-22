package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.melonhub.logging.LayerLoggingAspect;
import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import org.aspectj.lang.ProceedingJoinPoint;
import org.slf4j.MDC;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LayerLoggingAspectUnitTest {

    @Test
    @DisplayName("R37 MongoDB 日志写入失败时原业务调用仍正常返回")
    void logStoreFailureDoesNotFailBusinessCall() throws Throwable {
        AuditLogPort auditLogs = mock(AuditLogPort.class);
        when(auditLogs.query(org.mockito.ArgumentMatchers.any())).thenReturn(java.util.List.of());
        org.mockito.Mockito.doThrow(new IllegalStateException("database unavailable"))
                .when(auditLogs).record(org.mockito.ArgumentMatchers.any());
        ProceedingJoinPoint invocation = mock(ProceedingJoinPoint.class);
        when(invocation.proceed()).thenReturn("business result");
        when(invocation.getSignature()).thenReturn(mock(org.aspectj.lang.Signature.class));
        org.aspectj.lang.Signature signature = invocation.getSignature();
        when(signature.getDeclaringTypeName()).thenReturn("com.melonhub.rbac.service.ExampleService");
        when(signature.getDeclaringType()).thenReturn(ExampleService.class);
        when(signature.getName()).thenReturn("execute");

        MDC.put("requestId", "request-1234");
        MDC.put("actorId", "42");
        try {
            Object result = new LayerLoggingAspect(auditLogs, Runnable::run, java.util.Optional.empty()).record(invocation);
            assertThat(result).isEqualTo("business result");
            org.mockito.ArgumentCaptor<AuditLogEntry> entry = org.mockito.ArgumentCaptor.forClass(AuditLogEntry.class);
            org.mockito.Mockito.verify(auditLogs).record(entry.capture());
            assertThat(entry.getValue().requestId()).isEqualTo("request-1234");
            assertThat(entry.getValue().actorId()).isEqualTo(42L);
        } finally {
            MDC.clear();
        }
    }

    private static final class ExampleService {
    }
}
