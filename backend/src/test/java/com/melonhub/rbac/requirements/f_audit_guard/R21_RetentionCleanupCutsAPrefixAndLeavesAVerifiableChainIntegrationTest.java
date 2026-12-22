package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R21_RetentionCleanupCutsAPrefixAndLeavesAVerifiableChainIntegrationTest extends R21_AuditHashChainIntegrationFixture {
    @DisplayName("R21 审计保留期按前缀清理更新锚点后剩余链仍可验通")
    @Test void retentionCleanupCutsAPrefixAndLeavesAVerifiableChain() {
        rbacAudit(0);
        rbacAudit(1);
        long kept = lastAuditId();
        rbacAudit(2);
        long newest = lastAuditId();
        sealer.sealNow();
        long keptSeq = sealSeq(kept);
        db.update("UPDATE audit_events SET created_at=TIMESTAMPADD(DAY,?,CURRENT_TIMESTAMP) WHERE seal_seq<?", -EXPIRED_AGE_DAYS, keptSeq);
        while (sealer.purge(RETENTION_DAYS) == AuditSealUseCase.PURGE_BATCH) { /* drain */ }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE seal_seq<?", Long.class, keptSeq)).isZero();
        assertThat(db.queryForObject("SELECT anchor_seq FROM audit_seal WHERE id=1", Long.class)).isEqualTo(keptSeq - 1);
        Map<String, Object> result = sealer.verify(null, VERIFY_LIMIT);
        assertThat(result.get("ok")).isEqualTo(true);
        assertThat(result.get("firstId")).isEqualTo(kept);
        // Even when everything is past retention the chain end is kept, so the end can still be checked.
        db.update("UPDATE audit_events SET created_at=TIMESTAMPADD(DAY,?,CURRENT_TIMESTAMP) WHERE seal_seq IS NOT NULL", -EXPIRED_AGE_DAYS);
        sealer.purge(RETENTION_DAYS);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE seal_seq IS NOT NULL", Long.class)).isEqualTo(1L);
        assertThat(db.queryForObject("SELECT seal_seq FROM audit_events WHERE id=?", Long.class, newest)).isNotNull();
    }
}
