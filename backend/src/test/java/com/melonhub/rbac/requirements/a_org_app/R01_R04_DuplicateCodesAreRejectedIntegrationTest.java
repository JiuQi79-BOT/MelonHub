package com.melonhub.rbac.requirements.a_org_app;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class R01_R04_DuplicateCodesAreRejectedIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @ParameterizedTest
    @EnumSource(DuplicateTarget.class)
    @DisplayName("R1/R3 创建与修改均拒绝重复编码")
    void duplicateCodesAreRejected(DuplicateTarget test) throws Exception {
        if (test == DuplicateTarget.DEPARTMENT_CREATE || test == DuplicateTarget.DEPARTMENT_UPDATE) {
            create(DEPTS, new Requests.Department(NAME, DEPT + suffix), OK);
            var duplicate = new Requests.Department(UPDATED, DEPT + suffix);
            call(test == DuplicateTarget.DEPARTMENT_CREATE ? post(DEPTS) : put(DEPTS + "/" + d1), duplicate, CONFLICT);
        } else {
            createApp(APP);
            var duplicate = new Requests.Application(UPDATED, APP + suffix, DETAIL, OWNER);
            call(test == DuplicateTarget.APP_CREATE ? post(APPS) : put(APPS + "/" + a1), duplicate, CONFLICT);
        }
    }
}
