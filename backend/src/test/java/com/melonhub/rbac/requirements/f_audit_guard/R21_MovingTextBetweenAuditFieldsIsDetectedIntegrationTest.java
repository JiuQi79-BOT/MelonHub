package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dao.AuditDao;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R21 独立用例。 */
class R21_MovingTextBetweenAuditFieldsIsDetectedIntegrationTest extends R21_AuditHashChainIntegrationFixture {
    @DisplayName("R21 v2 长度前缀规范化哈希可检出跨审计字段挪移文本")
    @Test
    void movingTextBetweenAuditFieldsIsDetected() {
        HashMap<String, Object> original = new HashMap<String, Object>(Map.of("id", 1L, "actor", "left|mid", "action", "right", "target", "t", "detail", "", "source_ip", "", "ts", 0L));
        HashMap<String, Object> shifted = new HashMap<>(original);
        shifted.put("actor", "left");
        shifted.put("action", "mid|right");
        // The original "|"-joined form cannot tell these rows apart; the length-prefixed form can.
        assertThat(AuditDao.canonicalV1(shifted)).isEqualTo(AuditDao.canonicalV1(original));
        assertThat(AuditDao.canonicalV2(1, shifted)).isNotEqualTo(AuditDao.canonicalV2(1, original));
        rbacAudit(0);
        long id = lastAuditId();
        db.update("UPDATE audit_events SET actor='left|mid',action='right' WHERE id=?", id);
        sealer.sealNow();
        long from = sealSeq(id);
        assertThat(sealer.verify(from, 10_000).get("ok")).isEqualTo(true);
        db.update("UPDATE audit_events SET actor='left',action='mid|right' WHERE id=?", id);
        Map<String, Object> result = sealer.verify(from, 10_000);
        assertThat(result.get("ok")).isEqualTo(false);
        assertThat(result.get("problem")).isEqualTo("MODIFIED");
    }
}
