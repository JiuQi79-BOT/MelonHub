package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_HierarchyReimportDoesNotCreateOrInheritGrantsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @Test
    void hierarchyReimportDoesNotCreateOrInheritGrants() {
        var root = new Requests.DepartmentImportRow("根部门", "root-" + u1, "组长", null);
        var child = new Requests.DepartmentImportRow("子部门", "child-" + u1, null, root.code());
        var rows = new Requests.DepartmentImport(List.of(root, child));
        var before = db.queryForObject("SELECT COUNT(*) FROM global_role_grants", Long.class);
        assertThat(organization.importHierarchy(rows, "test")).containsEntry("created", 2);
        assertThat(organization.importHierarchy(rows, "test")).containsEntry("created", 0);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM global_role_grants", Long.class)).isEqualTo(before);
        assertThatThrownBy(() -> organization.importHierarchy(new Requests.DepartmentImport(List.of(
                new Requests.DepartmentImportRow("修改后的名称", child.code(), null, root.code()))), "test"))
                .isInstanceOf(ApiException.class);
    }
}
