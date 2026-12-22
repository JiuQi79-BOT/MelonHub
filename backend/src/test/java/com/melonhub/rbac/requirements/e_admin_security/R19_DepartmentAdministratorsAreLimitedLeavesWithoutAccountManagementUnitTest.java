package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.structured.admin.StructuredAdminHierarchyProcedures;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_DepartmentAdministratorsAreLimitedLeavesWithoutAccountManagementUnitTest extends R19_AdminTreeUnitFixture {
    @DisplayName("R19 部门管理员为限定部门的叶子节点且无账号角色管理功能（结构化与 DDD 双策略一致）")
    @Test
    void departmentAdministratorsAreLimitedLeavesWithoutAccountManagement() {
        List<AccountNode> nodes = List.of(
                manager(1L, "root", null, "SUPER_ADMIN", null),
                department(8L, "unlimited", 1L, "DEPT_ROLE", Set.of()),
                department(9L, "delegating", 1L, "MANAGER_ROLE", Set.of(1L)),
                department(10L, "parent", 1L, "DEPT_ROLE", Set.of(1L)),
                department(11L, "child", 10L, "DEPT_ROLE", Set.of(1L)));
        List<String> dddViolations = toHierarchy(nodes).violations();
        List<String> structuredViolations = StructuredAdminHierarchyProcedures.findViolations(nodes, ROLES);
        assertThat(dddViolations).isEqualTo(structuredViolations)
                .anyMatch(p -> p.startsWith("unlimited：部门管理员必须指定所管理的部门"))
                .anyMatch(p -> p.startsWith("delegating：部门管理员不能拥有管理管理员账号或角色的功能"))
                .anyMatch(p -> p.startsWith("parent：部门管理员不能有下级管理员"));
    }
}
