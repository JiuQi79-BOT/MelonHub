package com.melonhub.rbac.service.port.audit;

import java.time.Instant;

/** 运行日志检索条件。 */
public record AuditLogQuery(String requestId, Long actorId, Instant from, Instant to, int page, int size) {
}
