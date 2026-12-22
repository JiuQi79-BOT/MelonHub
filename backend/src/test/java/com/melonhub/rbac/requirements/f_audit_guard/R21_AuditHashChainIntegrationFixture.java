package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.dao.AuditDao;
import com.melonhub.rbac.requirements.support.GovernanceIntegrationSupport;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R21（见 doc/requirements.md）。 */
abstract class R21_AuditHashChainIntegrationFixture extends GovernanceIntegrationSupport {

    void assertTamperingDetected(long from) {
        Map<String, Object> result = sealer.verify(from, 10_000);
        assertThat(result.get("ok")).isEqualTo(false);
        assertThat(result.get("problem")).isEqualTo("MODIFIED");
    }
}
