package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.structured.admin.StructuredAdminHierarchyProcedures;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_AChildNeverExceedsItsParentUnitTest extends R19_AdminTreeUnitFixture {
    @DisplayName("R19 下级管理员的功能、部门与软件范围不得超出上级（结构化与 DDD 双策略一致）")
    @Test
    void aChildNeverExceedsItsParent() {
        List<AccountNode> nodes = List.of(
                manager(1L, "root", null, "SUPER_ADMIN", null),
                manager(2L, "east", 1L, "MANAGER_ROLE", Set.of(1L, 2L)),
                department(5L, "wide", 2L, "DEPT_ROLE", Set.of(1L, 3L)),
                manager(6L, "everywhere", 2L, "DEPT_ROLE", null),
                manager(7L, "stronger", 2L, "SUPER_ADMIN", Set.of(1L)));
        List<String> dddViolations = toHierarchy(nodes).violations();
        List<String> structuredViolations = StructuredAdminHierarchyProcedures.findViolations(nodes, ROLES);
        assertThat(dddViolations).isEqualTo(structuredViolations).hasSize(3)
                .anyMatch(p -> p.startsWith("wide：部门范围超出上级"))
                .anyMatch(p -> p.startsWith("everywhere：部门范围超出上级"))
                .anyMatch(p -> p.startsWith("stronger：角色功能超出上级"));
    }
}
