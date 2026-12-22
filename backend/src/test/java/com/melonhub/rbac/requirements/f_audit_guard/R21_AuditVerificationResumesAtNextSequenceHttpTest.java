package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

class R21_AuditVerificationResumesAtNextSequenceHttpTest extends AuditOperationsHttpFixture {
    @Test
    void auditVerificationResumesAtTheNextSequenceAndChecksTheLastRecord() throws Exception {
        String actor = seedAudit();
        auditSeal.sealNow();
        long firstSequence = db.queryForObject("SELECT MIN(seal_seq) FROM audit_events WHERE actor=?", Long.class, actor);
        long lastSequence = db.queryForObject("SELECT MAX(seal_seq) FROM audit_events WHERE actor=?", Long.class, actor);
        exchange(get(VERIFY), null, UNAUTHORIZED);
        call(get(VERIFY).param("fromSeq", NOT_A_NUMBER), null, BAD);
        call(get(VERIFY).param("limit", NOT_A_NUMBER), null, BAD);
        JsonNode first = call(get(VERIFY).param("fromSeq", String.valueOf(firstSequence)).param("limit", BELOW_MINIMUM),
                null, OK);
        assertThat(first.required("ok").asBoolean()).isTrue();
        assertThat(first.required("complete").asBoolean()).isFalse();
        assertThat(first.required("checked").asInt()).isOne();
        assertThat(first.required("nextSeq").asLong()).isEqualTo(firstSequence + 1);

        for (String limit : java.util.List.of(UPPER_LIMIT, ABOVE_MAXIMUM)) {
            JsonNode remaining = call(get(VERIFY).param("fromSeq", first.required("nextSeq").asText()).param("limit", limit),
                    null, OK);
            assertThat(remaining.required("ok").asBoolean()).isTrue();
            assertThat(remaining.required("complete").asBoolean()).isTrue();
            assertThat(remaining.required("lastSeq").asLong()).isEqualTo(lastSequence);
        }
    }
}
