package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_DepartmentAdministratorsSeeAndChangeOnlyTheirDepartmentsIntegrationTest extends R19_AdminTreeIntegrationFixture {
    @DisplayName("R19 部门管理员仅可见并操作所管部门数据")
    @Test
    void departmentAdministratorsSeeAndChangeOnlyTheirDepartments() throws Exception {
        as(top, post("/api/admin/accounts"), account("dep", departmentRole, "DEPARTMENT", List.of(d1))).andExpect(status().isOk());
        String dep = login("dep-" + s);
        as(dep, get("/api/auth/me"), null).andExpect(jsonPath("$.kind").value("DEPARTMENT"))
                .andExpect(jsonPath("$.allDepartments").value(false)).andExpect(jsonPath("$.departmentIds[0]").value(d1));
        as(dep, get("/api/admin/departments"), null).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(d1));


        as(dep, get("/api/admin/authorization/users/" + inD2 + "/roles"), null).andExpect(status().isForbidden());
        as(dep, get("/api/admin/authorization/governance"), null).andExpect(status().isForbidden());
        // Department staff see their own members and can change the account status within scope.
        as(dep, get("/api/admin/users").param("keyword", s), null).andExpect(jsonPath("$.total").value(2));
        as(dep, get("/api/admin/users").param("departmentId", "" + d2), null).andExpect(status().isForbidden());
        as(dep, post("/api/admin/users"), new Requests.User("New", "new-" + s, "", List.of(d2))).andExpect(status().isForbidden());
        as(dep, post("/api/admin/users"), new Requests.User("New", "new-" + s, "", List.of(d1))).andExpect(status().isForbidden());
        as(dep, put("/api/admin/users/" + inBoth), new Requests.User("Renamed", "both-" + s, "", List.of(d1, d2))).andExpect(status().isForbidden());
        as(dep, put("/api/admin/users/" + inBoth), new Requests.User("Both " + s, "both-" + s, "", List.of(d1))).andExpect(status().isForbidden());
        as(dep, put("/api/admin/users/" + inBoth), new Requests.User("Both " + s, "both-" + s, "", List.of(d2))).andExpect(status().isForbidden());
        as(dep, patch("/api/admin/users/" + inD2 + "/status"), Map.of("enabled", false)).andExpect(status().isForbidden());
        as(dep, patch("/api/admin/users/" + inD1 + "/status"), Map.of("enabled", false)).andExpect(status().isOk());

        as(dep, get("/api/admin/audit").param("departmentId", "" + d2), null).andExpect(jsonPath("$.total").value(0));
        as(dep, get("/api/admin/audit").param("departmentId", "" + d1), null).andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThan(0)));
        as(dep, post("/api/admin/users/import"), new Requests.UserImport(List.of(new Requests.UserImportRow("I", "imp-" + s, "", List.of("t1-" + s)))))
                .andExpect(status().isForbidden());
        as(dep, get("/api/admin/accounts"), null).andExpect(status().isForbidden());
    }
}
