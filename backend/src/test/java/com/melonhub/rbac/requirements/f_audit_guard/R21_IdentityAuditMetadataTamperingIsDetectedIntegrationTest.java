package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R21_IdentityAuditMetadataTamperingIsDetectedIntegrationTest extends R21_AuditHashChainIntegrationFixture {
    @DisplayName("R21 统一身份审计元数据纳入哈希链校验")
    @Test void identityAuditMetadataTamperingIsDetected() {
        rbacAudit(0);
        long id = lastAuditId();
        String requestId = UUID.randomUUID().toString();
        db.update("UPDATE audit_events SET request_id=?,identity_type='score_changed',identity_object_type='course',identity_object_id='cpm-course-42' WHERE id=?",
                requestId, id);
        sealer.sealNow();
        long from = sealSeq(id);
        assertThat(sealer.verify(from, VERIFY_LIMIT).get("ok")).isEqualTo(true);

        db.update("UPDATE audit_events SET request_id=? WHERE id=?", UUID.randomUUID().toString(), id);
        assertTamperingDetected(from);
        db.update("UPDATE audit_events SET request_id=? WHERE id=?", requestId, id);
        assertThat(sealer.verify(from, VERIFY_LIMIT).get("ok")).isEqualTo(true);

        db.update("UPDATE audit_events SET identity_type='group_changed' WHERE id=?", id);
        assertTamperingDetected(from);
        db.update("UPDATE audit_events SET identity_type='score_changed' WHERE id=?", id);
        assertThat(sealer.verify(from, VERIFY_LIMIT).get("ok")).isEqualTo(true);

        db.update("UPDATE audit_events SET identity_object_type='teacher' WHERE id=?", id);
        assertTamperingDetected(from);
        db.update("UPDATE audit_events SET identity_object_type='course' WHERE id=?", id);
        assertThat(sealer.verify(from, VERIFY_LIMIT).get("ok")).isEqualTo(true);

        db.update("UPDATE audit_events SET identity_object_id='cpm-course-43' WHERE id=?", id);
        assertTamperingDetected(from);
    }
}
