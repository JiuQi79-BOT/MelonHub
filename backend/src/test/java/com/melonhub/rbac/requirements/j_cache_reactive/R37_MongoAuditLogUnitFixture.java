package com.melonhub.rbac.requirements.j_cache_reactive;

import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import java.time.Instant;

/** R37 MongoDB 日志集合命名和敏感字段过滤的纯单元测试。 */
abstract class R37_MongoAuditLogUnitFixture {

    protected static final Instant MONTH = Instant.parse("2026-12-31T16:00:00Z");
    protected static final Instant OLDER = Instant.parse("2026-12-31T12:00:00Z");
    protected static final Instant NEWER = Instant.parse("2027-01-01T12:00:00Z");
    protected static final Instant FROM = Instant.parse("2026-12-30T00:00:00Z");
    protected static final Instant TO = Instant.parse("2027-01-02T00:00:00Z");
    protected static final String DEC = "audit_2026_12", JAN = "audit_2027_01";
    protected static final String REQUEST = "request-1234", ROUTE = "/auth/me";
    protected static final String RAW = "password=abc token=xyz name=张三 phone=13800000000";
    protected static final String MASKED = "password=[REDACTED] token=[REDACTED] name=[REDACTED] phone=[REDACTED]";
    protected static final long ACTOR = 42L, DURATION = 4L;
    protected static final int FIRST = 1, SECOND = 2, EMPTY = 3, SIZE = 1;
    protected static final AuditLogEntry ENTRY = new AuditLogEntry(MONTH, "INFO", "controller", "Controller",
            "read", DURATION, null, REQUEST, ACTOR, RAW, "route", ROUTE, RAW);

}
