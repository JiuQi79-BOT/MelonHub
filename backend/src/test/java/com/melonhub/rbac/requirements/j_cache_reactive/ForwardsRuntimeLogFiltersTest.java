package com.melonhub.rbac.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 独立用例。 */
class ForwardsRuntimeLogFiltersTest extends AuditRuntimeControllerFixture {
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
}
