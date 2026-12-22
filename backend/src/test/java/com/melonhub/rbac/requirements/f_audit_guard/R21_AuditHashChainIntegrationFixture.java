package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import java.util.Map;

/** 对应需求：R21（见 doc/requirements.md）。 */
abstract class R21_AuditHashChainIntegrationFixture extends GovernanceIntegrationSupport {

    protected static final int VERIFY_LIMIT = 10_000, RETENTION_DAYS = 180, EXPIRED_AGE_DAYS = 200;
    protected static final String MODIFIED = "MODIFIED", TAIL_MISSING = "TAIL_MISSING";
    protected static final String FIRST_ACTOR = "left|mid", FIRST_ACTION = "right", SHIFTED_ACTOR = "left", SHIFTED_ACTION = "mid|right";
    protected static final Map<String, Object> ORIGINAL = Map.of("id", 1L, "actor", FIRST_ACTOR, "action", FIRST_ACTION,
            "target", "t", "detail", "", "source_ip", "", "ts", 0L);

    protected void assertTamperingDetected(long from) {
        Map<String, Object> result = sealer.verify(from, VERIFY_LIMIT);
        assertThat(result.get("ok")).isEqualTo(false);
        assertThat(result.get("problem")).isEqualTo(MODIFIED);
    }
}
