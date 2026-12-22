package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_ManagersCreateAdministratorsOnlyWithinTheirOwnScopeIntegrationTest extends R19_AdminTreeIntegrationFixture {
    @DisplayName("R19 上级管理员仅可在自身权限与范围内创建下级账号")
    @Test
    void managersCreateAdministratorsOnlyWithinTheirOwnScope() throws Exception {
        as(top, post("/api/admin/accounts"), account("m1", managerRole, "MANAGER", List.of(d1, d2))).andExpect(status().isOk());
        String manager = login("m1-" + s);
        as(manager, post("/api/admin/accounts"), account("dep1", departmentRole, "DEPARTMENT", List.of(d1))).andExpect(status().isOk());
        // Outside its departments, wider than itself, or a department administrator that could manage accounts.
        as(manager, post("/api/admin/accounts"), account("dep3", departmentRole, "DEPARTMENT", List.of(d3))).andExpect(status().isConflict());
        as(manager, post("/api/admin/accounts"), account("wide", departmentRole, "MANAGER", null)).andExpect(status().isConflict());
        as(manager, post("/api/admin/accounts"), account("depmgr", managerRole, "DEPARTMENT", List.of(d1))).andExpect(status().isConflict());
        as(manager, post("/api/admin/accounts"), account("super", AdminPrincipal.SUPER_ADMIN, "MANAGER", List.of(d1))).andExpect(status().isConflict());

        ArrayList<String> listed = new ArrayList<String>();
        json(as(manager, get("/api/admin/accounts"), null).andExpect(status().isOk())).forEach(a -> listed.add(a.get("username").asText()));
        assertThat(listed).containsExactlyInAnyOrder("m1-" + s, "dep1-" + s);
        as(manager, put("/api/admin/accounts/" + auth.principal("top-" + s).id()), Map.of("role", "ADMIN", "enabled", true)).andExpect(status().isForbidden());
        as(manager, delete("/api/admin/accounts/" + auth.principal("top-" + s).id()), null).andExpect(status().isForbidden());
        // Its own scope and role are decided above it.
        as(manager, put("/api/admin/accounts/" + auth.principal("m1-" + s).id()), Map.of("role", managerRole, "enabled", true, "allDepartments", true)).andExpect(status().isBadRequest());
        // Platform-wide functions need an account over all departments, even when the role grants them.
        as(manager, post("/api/admin/applications"), Map.of("name", "x", "code", "x-" + s)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("该功能只对可管理全部部门的管理员开放"));

        // A department administrator is a leaf: it cannot create accounts at all.
        String department = login("dep1-" + s);
        as(department, post("/api/admin/accounts"), account("leaf", departmentRole, "DEPARTMENT", List.of(d1))).andExpect(status().isForbidden());

        as(top, delete("/api/admin/accounts/" + auth.principal("m1-" + s).id()), null).andExpect(status().isConflict());
        as(top, delete("/api/admin/accounts/" + auth.principal("dep1-" + s).id()), null).andExpect(status().isOk());
        as(top, delete("/api/admin/accounts/" + auth.principal("m1-" + s).id()), null).andExpect(status().isOk());
    }
}
