package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.controller.GovernanceController;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminAccess;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AuditOperationsHttpTest extends RequirementHttpSupport {
    private static final String AUDIT = ADMIN + "/audit", EXPORT = AUDIT + "/export", VERIFY = AUDIT + "/verify";
    private static final String ACTOR_PREFIX = "admin-audit-", EVENT = "REQUIREMENT_AUDIT";
    private static final String OLDER = "批次 第一条", NEWER = "批次 第二条", HIDDEN = "批次 外部应用";
    private static final String PAGE_ONE = "1", PAGE_TWO = "2", SIZE_ONE = "1", BELOW_MINIMUM = "0";
    private static final String UPPER_LIMIT = "50000", ABOVE_MAXIMUM = "50001", NOT_A_NUMBER = "invalid";
    private static final String INVALID_DATE = "2026-02-30";

    private static final long START_SEQUENCE = 42L;
    private static final int VERIFY_LIMIT = 50_000, VERIFY_MAX_REQUESTS = 2;

    @Autowired private AuditSealUseCase auditSeal;

    @Test
    void auditQueriesAndExportsUseIdenticalScopeAndFiltersAcrossPages() throws Exception {
        String actor = seedAudit();
        String scoped = login(account(AdminPrincipal.APP_ADMIN, java.util.List.of(a1)));
        exchange(get(AUDIT), null, UNAUTHORIZED);
        exchange(get(EXPORT), null, UNAUTHORIZED);
        var query = get(AUDIT).header("Authorization", scoped).param("actor", actor).param("action", EVENT);
        JsonNode first = exchange(query.param("page", BELOW_MINIMUM).param("size", SIZE_ONE), null, OK);
        assertThat(first.required("total").asInt()).isEqualTo(2);
        assertThat(first.required("items").get(0).required("target").asText()).isEqualTo(NEWER);

        JsonNode second = exchange(get(AUDIT).header("Authorization", scoped).param("actor", actor)
                .param("page", PAGE_TWO).param("size", SIZE_ONE), null, OK);
        assertThat(second.required("items").get(0).required("target").asText()).isEqualTo(OLDER);
        JsonNode export = exchange(get(EXPORT).header("Authorization", scoped)
                .param("actor", actor).param("action", EVENT), null, OK);
        assertThat(export.required("items")).extracting(row -> row.required("target").asText())
                .containsExactly(NEWER, OLDER);
        JsonNode global = call(get(AUDIT).param("actor", actor).param("action", EVENT).param("page", PAGE_ONE), null, OK);
        assertThat(global.required("total").asInt()).isEqualTo(3);
        exchange(get(AUDIT).header("Authorization", scoped).param("from", INVALID_DATE), null, BAD);
        exchange(get(EXPORT).header("Authorization", scoped).param("to", INVALID_DATE), null, BAD);
    }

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

    @Test
    void auditVerifyNormalizesBothMaximumLimitInputsBeforeCallingTheUseCase() throws Exception {
        AuditSealUseCase audit = mock(AuditSealUseCase.class);
        var controller = new GovernanceController(null, null, null, audit, null, null);
        var http = MockMvcBuilders.standaloneSetup(controller).build();

        for (String limit : java.util.List.of(UPPER_LIMIT, ABOVE_MAXIMUM)) {
            http.perform(get(VERIFY).param("fromSeq", Long.toString(START_SEQUENCE)).param("limit", limit)
                            .requestAttr(AdminAccess.ATTRIBUTE, ROOT))
                    .andExpect(status().isOk());
        }

        ArgumentCaptor<Integer> applied = ArgumentCaptor.forClass(Integer.class);
        verify(audit, times(VERIFY_MAX_REQUESTS)).verify(eq(START_SEQUENCE), applied.capture());
        assertThat(applied.getAllValues()).containsExactly(VERIFY_LIMIT, VERIFY_LIMIT);
    }

    private String seedAudit() {
        String actor = ACTOR_PREFIX + suffix;
        r.audit(actor, EVENT, OLDER, d1, a1);
        r.audit(actor, EVENT, NEWER, d1, a1);
        r.audit(actor, EVENT, HIDDEN, d1, a2);
        return actor;
    }
}
