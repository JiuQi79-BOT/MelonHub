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
class R19_DepartmentAndSoftwareAdminsUseDifferentScopeAxesIntegrationTest extends R19_AdminTreeIntegrationFixture {
    @DisplayName("R19 部门管理员与软件管理员按不同范围轴划定权限")
    @Test
    void departmentAndSoftwareAdminsUseDifferentScopeAxes() throws Exception {
        long anotherApp = ((Number) r.application(new Requests.Application("Other App", "other-" + s, ""), "test").get("id")).longValue();
        as(top, post("/api/admin/accounts"), account("dept-axis", "DEPARTMENT_ADMIN", "DEPARTMENT", List.of(d1)))
                .andExpect(status().isOk());
        Map<String, Object> software = account("app-axis", "APP_ADMIN", "MANAGER", null);
        as(top, post("/api/admin/accounts"), software).andExpect(status().isConflict());
        software.put("allApplications", false);
        software.put("applicationIds", List.of(a1));
        as(top, post("/api/admin/accounts"), software).andExpect(status().isOk());

        String departmentToken = login("dept-axis-" + s);
        as(departmentToken, get("/api/auth/me"), null).andExpect(jsonPath("$.allApplications").value(true))
                .andExpect(jsonPath("$.allDepartments").value(false));

        as(departmentToken, get("/api/admin/authorization/roles"), null).andExpect(status().isForbidden());
        String softwareToken = login("app-axis-" + s);
        as(softwareToken, get("/api/auth/me"), null).andExpect(jsonPath("$.allApplications").value(false))
                .andExpect(jsonPath("$.allDepartments").value(true));
        as(softwareToken, get("/api/admin/authorization/applications/" + a1 + "/permissions"), null).andExpect(status().isOk());
        as(softwareToken, get("/api/admin/authorization/applications/" + anotherApp + "/permissions"), null).andExpect(status().isForbidden());
    }
}
