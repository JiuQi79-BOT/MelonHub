package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class R01_R04_ConflictingAndCyclicDepartmentsCannotBeImportedIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R1 拒绝冲突、环和顺序无效的部门导入")
    @ParameterizedTest
    @EnumSource(BadHierarchy.class)
    void conflictingAndCyclicDepartmentsCannotBeImported(BadHierarchy test) throws Exception {
        var input = switch (test) {
            case DUPLICATE_CODE -> hierarchy(root(), new Requests.DepartmentImportRow(CHILD_NAME, root().code(), null, null));
            case DUPLICATE_NAME -> hierarchy(root(), new Requests.DepartmentImportRow(ROOT_NAME, child().code(), null, null));
            case SELF_PARENT -> hierarchy(new Requests.DepartmentImportRow(ROOT_NAME, root().code(), null, root().code()));
            case CYCLE -> hierarchy(child(), new Requests.DepartmentImportRow(ROOT_NAME, root().code(), null, child().code()));
            case ABSENT_PARENT -> hierarchy(new Requests.DepartmentImportRow(CHILD_NAME, child().code(), null, ABSENT_PARENT));
            case CHILD_FIRST -> hierarchy(child(), root());
        };
        JsonNode before = view(DEPTS);
        call(post(DEPARTMENT_IMPORT), input, test == BadHierarchy.ABSENT_PARENT || test == BadHierarchy.CHILD_FIRST ? BAD : CONFLICT);
        assertThat(view(DEPTS)).isEqualTo(before);
    }
}
