package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_ConflictingAndCyclicDepartmentsCannotBeImportedIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @Test
    void conflictingAndCyclicDepartmentsCannotBeImported() {
        var one = new Requests.DepartmentImportRow("一级", "a", "组长", null);
        var two = new Requests.DepartmentImportRow("二级", "b", null, "a");
        for (List<Requests.DepartmentImportRow> invalid : List.of(
                List.of(one, one),
                List.of(one, new Requests.DepartmentImportRow("一级", "b", null, null)),
                List.of(new Requests.DepartmentImportRow("一级", "a", null, "a")),
                List.of(two, new Requests.DepartmentImportRow("一级", "a", "组长", "b")),
                List.of(new Requests.DepartmentImportRow("一级", "absent-node", null, "missing-parent")),
                List.of(two, one))) {
            assertThatThrownBy(() -> organization.importHierarchy(new Requests.DepartmentImport(invalid), "test"))
                    .isInstanceOf(ApiException.class);
        }
    }
}
