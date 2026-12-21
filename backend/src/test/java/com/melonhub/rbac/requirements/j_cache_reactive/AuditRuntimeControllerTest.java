package com.melonhub.rbac.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

class AuditRuntimeControllerTest {

    @Test
    @DisplayName("R37 管理端按请求、操作人和时间范围查询运行日志")
    @SuppressWarnings("unchecked")
    void forwardsRuntimeLogFilters() {
        AuditLogPort logs = mock(AuditLogPort.class);
        AuditLogEntry entry = new AuditLogEntry(Instant.parse("2026-12-20T00:00:00Z"), "INFO", "controller",
                "ExampleController", "get", 2, null, "request-1234", 42L, "get", null, null, "OK");
        when(logs.query(any())).thenReturn(List.of(entry));
        Map<String, Object> result = (Map<String, Object>) controller(logs).runtimeAudit("request-1234", 42L,
                Instant.parse("2026-12-19T00:00:00Z"), Instant.parse("2026-12-21T00:00:00Z"), 1, 50);

        assertThat(result).containsEntry("available", true).containsEntry("items", List.of(entry));
        ArgumentCaptor<AuditLogQuery> query = ArgumentCaptor.forClass(AuditLogQuery.class);
        verify(logs).query(query.capture());
        assertThat(query.getValue()).isEqualTo(new AuditLogQuery("request-1234", 42L,
                Instant.parse("2026-12-19T00:00:00Z"), Instant.parse("2026-12-21T00:00:00Z"), 1, 50));
    }

    @Test
    @DisplayName("R37 MongoDB 日志查询失败时管理请求仍返回不可用状态")
    @SuppressWarnings("unchecked")
    void returnsUnavailableWhenLogQueryFails() {
        AuditLogPort logs = mock(AuditLogPort.class);
        when(logs.query(any())).thenThrow(new IllegalStateException("database unavailable"));

        Map<String, Object> result = (Map<String, Object>) controller(logs).runtimeAudit(null, null, null, null, 1, 50);
        assertThat(result)
                .containsEntry("available", false).containsEntry("items", List.of());
    }

    private static AdminController controller(AuditLogPort logs) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("auditLogPort", logs);
        return new AdminController(mock(RbacUseCase.class), mock(IdentityUseCase.class),
                beans.getBeanProvider(AuditLogPort.class));
    }
}
