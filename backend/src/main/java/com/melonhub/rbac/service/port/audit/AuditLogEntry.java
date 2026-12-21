package com.melonhub.rbac.service.port.audit;

import java.time.Instant;

/** 运行日志最小记录，禁止携带密码、令牌、姓名或电话号码原文。 */
public record AuditLogEntry(Instant timestamp, String level, String layer, String className,
                            String methodName, long durationMs, String exceptionType, String requestId,
                            Long actorId, String action, String targetType, String targetId, String result) {
}
