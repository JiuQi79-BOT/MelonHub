package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_RoleChangesMustKeepEveryAccountWithinItsParentIntegrationTest extends R19_AdminTreeIntegrationFixture {
    @DisplayName("R19 修改角色功能时全树仍须满足下级不越上级约束")
    @Test
    void roleChangesMustKeepEveryAccountWithinItsParent() throws Exception {
        as(top, post("/api/admin/accounts"), account("m1", managerRole, "MANAGER", List.of(d1, d2))).andExpect(status().isOk());
        as(login("m1-" + s), post("/api/admin/accounts"), account("dep1", departmentRole, "DEPARTMENT", List.of(d1))).andExpect(status().isOk());
        ArrayList<String> withAccounts = new ArrayList<>(DEPARTMENT_FUNCTIONS);
        withAccounts.add("account.manage");
        as(top, put("/api/admin/admin-roles/" + departmentRole), new Requests.AdminRoleUpdate("部门管理员", "", withAccounts)).andExpect(status().isConflict());
        ArrayList<String> narrower = new ArrayList<>(List.of("org.view", "authorization.view", "account.manage"));
        as(top, put("/api/admin/admin-roles/" + managerRole), new Requests.AdminRoleUpdate("部门经理", "", narrower)).andExpect(status().isConflict());
        ArrayList<String> wider = new ArrayList<>(DEPARTMENT_FUNCTIONS);
        wider.addAll(List.of("account.manage", "application.manage", "system.view"));
        as(top, put("/api/admin/admin-roles/" + managerRole), new Requests.AdminRoleUpdate("部门经理", "", wider)).andExpect(status().isOk());
    }
}
