package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_ADepartmentThatLimitsAnAdministratorCannotBeDeletedIntegrationTest extends R19_AdminTreeIntegrationFixture {
    @DisplayName("R1/R19 被管理员部门范围引用的部门不可删除")
    @Test
    void aDepartmentThatLimitsAnAdministratorCannotBeDeleted() throws Exception {
        long d4 = r.department(new Requests.Department("Tree Four", "t4-" + s), null, "test");
        as(top, post("/api/admin/accounts"), account("dep4", departmentRole, "DEPARTMENT", List.of(d4))).andExpect(status().isOk());
        as(top, delete("/api/admin/departments/" + d4), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("管理员")));
    }
}
