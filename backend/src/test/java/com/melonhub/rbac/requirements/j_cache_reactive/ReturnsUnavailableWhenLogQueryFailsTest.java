package com.melonhub.rbac.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class ReturnsUnavailableWhenLogQueryFailsTest extends AuditRuntimeControllerFixture {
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
}
