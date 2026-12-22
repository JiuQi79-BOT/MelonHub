package com.melonhub.rbac.requirements.f_audit_guard;

import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import org.springframework.beans.factory.annotation.Autowired;

abstract class AuditOperationsHttpFixture extends RequirementHttpSupport {
    protected static final String AUDIT = ADMIN + "/audit", EXPORT = AUDIT + "/export", VERIFY = AUDIT + "/verify";
    protected static final String ACTOR_PREFIX = "admin-audit-", EVENT = "REQUIREMENT_AUDIT";
    protected static final String OLDER = "批次 第一条", NEWER = "批次 第二条", HIDDEN = "批次 外部应用";
    protected static final String PAGE_ONE = "1", PAGE_TWO = "2", SIZE_ONE = "1", BELOW_MINIMUM = "0";
    protected static final String UPPER_LIMIT = "50000", ABOVE_MAXIMUM = "50001", NOT_A_NUMBER = "invalid";
    protected static final String INVALID_DATE = "2026-02-30";

    protected static final long START_SEQUENCE = 42L;
    protected static final int VERIFY_LIMIT = 50_000, VERIFY_MAX_REQUESTS = 2;

    @Autowired protected AuditSealUseCase auditSeal;

    protected String seedAudit() {
        String actor = ACTOR_PREFIX + suffix;
        r.audit(actor, EVENT, OLDER, d1, a1);
        r.audit(actor, EVENT, NEWER, d1, a1);
        r.audit(actor, EVENT, HIDDEN, d1, a2);
        return actor;
    }
}
