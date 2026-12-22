package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R21 独立用例。 */
class R21_LateCommittedRowsJoinTheChainAndRemovedTailIsDetectedIntegrationTest extends R21_AuditHashChainIntegrationFixture {
    @DisplayName("R21 晚提交小 ID 审计记录按封存序入链并检出链尾缺失")
    @Test
    void lateCommittedRowsJoinTheChainAndRemovedTailIsDetected() {
        sealer.sealNow();
        rbacAudit(0);
        long late = lastAuditId();
        rbacAudit(1);
        long sealedFirst = lastAuditId();
        // Stand in for a transaction that has not committed yet: its id exists, its row is not visible.
        Map<String, Object> row = db.queryForMap("SELECT actor,action,target,detail,source_ip FROM audit_events WHERE id=?", late);
        db.update("DELETE FROM audit_events WHERE id=?", late);
        sealer.sealNow();
        db.update("INSERT INTO audit_events(id,actor,action,target,detail,source_ip) VALUES (?,?,?,?,?,?)",
                late, row.get("actor"), row.get("action"), row.get("target"), row.get("detail"), row.get("source_ip"));
        sealer.sealNow();
        long from = sealSeq(sealedFirst);
        assertThat(sealSeq(late)).as("late row is appended, not skipped").isEqualTo(from + 1);
        Map<String, Object> whole = sealer.verify(from, 10_000);
        assertThat(whole.get("ok")).isEqualTo(true);
        assertThat(whole.get("checked")).isEqualTo(2L);
        assertThat(whole.get("complete")).isEqualTo(true);
        // Removing the newest sealed row leaves an intact but shorter chain; the recorded chain end exposes it.
        db.update("DELETE FROM audit_events WHERE id=?", late);
        Map<String, Object> cut = sealer.verify(from, 10_000);
        assertThat(cut.get("ok")).isEqualTo(false);
        assertThat(cut.get("problem")).isEqualTo("TAIL_MISSING");
        db.update("DELETE FROM audit_events WHERE seal_seq IS NOT NULL");
        Map<String, Object> emptied = sealer.verify(null, 10_000);
        assertThat(emptied.get("ok")).isEqualTo(false);
        assertThat(emptied.get("problem")).isEqualTo("TAIL_MISSING");
    }
}
