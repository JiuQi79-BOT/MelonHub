package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.controller.GovernanceController;
import com.melonhub.rbac.security.AdminAccess;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class R21_AuditVerifyNormalizesMaximumLimitHttpTest extends AuditOperationsHttpFixture {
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
}
