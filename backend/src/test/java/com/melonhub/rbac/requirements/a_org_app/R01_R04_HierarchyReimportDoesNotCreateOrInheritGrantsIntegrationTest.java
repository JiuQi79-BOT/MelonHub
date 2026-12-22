package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_HierarchyReimportDoesNotCreateOrInheritGrantsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R1/R2a 父先于子的组织导入可重放，稳定关系且不创建授权")
    @Test void hierarchyReimportDoesNotCreateOrInheritGrants() throws Exception {
        var rows = hierarchy(root(), child());
        JsonNode grantsBefore = view(grants());
        assertImportCounts(call(post(DEPARTMENT_IMPORT), rows, OK), 2, 0);
        long rootId = departmentId(root().code());
        long childId = departmentId(child().code());
        assertImportCounts(call(post(DEPARTMENT_IMPORT), rows, OK), 0, 2);
        assertThat(departmentId(root().code())).isEqualTo(rootId);
        assertThat(departmentId(child().code())).isEqualTo(childId);
        assertThat(db.queryForObject("SELECT parent_id FROM departments WHERE id=?", Long.class, childId)).isEqualTo(rootId);
        assertThat(db.queryForObject("SELECT manager_name FROM departments WHERE id=?", String.class, rootId)).isEqualTo(MANAGER);
        assertThat(view(grants())).isEqualTo(grantsBefore);

        call(post(DEPARTMENT_IMPORT), hierarchy(new Requests.DepartmentImportRow(UPDATED, child().code(), null, root().code())), CONFLICT);
        call(delete(DEPTS + "/" + rootId), null, CONFLICT);
    }
}
