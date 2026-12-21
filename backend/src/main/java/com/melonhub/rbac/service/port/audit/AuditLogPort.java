package com.melonhub.rbac.service.port.audit;

import java.util.List;

/** 独立运行日志存储端口，业务请求不依赖日志库可用性。 */
public interface AuditLogPort {
    void record(AuditLogEntry entry);

    List<AuditLogEntry> query(AuditLogQuery query);
}
