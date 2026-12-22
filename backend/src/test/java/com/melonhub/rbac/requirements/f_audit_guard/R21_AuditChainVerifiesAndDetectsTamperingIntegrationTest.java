package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R21 独立用例。 */
class R21_AuditChainVerifiesAndDetectsTamperingIntegrationTest extends R21_AuditHashChainIntegrationFixture {
    @DisplayName("R21 审计哈希链校验通过并可检出记录篡改")
    @Test
    void auditChainVerifiesAndDetectsTampering() {
        rbacAudit(0);
        long first = lastAuditId();
        rbacAudit(1);
        rbacAudit(2);
        sealer.sealNow();
        long from = sealSeq(first);
        Map<String, Object> before = sealer.verify(from, 10_000);
        assertThat(before.get("ok")).isEqualTo(true);
        assertThat(before.get("complete")).isEqualTo(true);
        long tampered = lastAuditId();
        db.update("UPDATE audit_events SET detail='篡改内容' WHERE id=?", tampered);
        Map<String, Object> after = sealer.verify(from, 10_000);
        assertThat(after.get("ok")).isEqualTo(false);
        assertThat(after.get("problem")).isEqualTo("MODIFIED");
        assertThat(((Number) after.get("brokenAt")).longValue()).isEqualTo(tampered);
    }
}
