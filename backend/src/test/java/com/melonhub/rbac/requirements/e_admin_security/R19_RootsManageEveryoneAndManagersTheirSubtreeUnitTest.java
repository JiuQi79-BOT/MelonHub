package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy;
import com.melonhub.rbac.service.structured.admin.StructuredAdminHierarchyProcedures;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_RootsManageEveryoneAndManagersTheirSubtreeUnitTest extends R19_AdminTreeUnitFixture {
    @DisplayName("R19 顶级管理员管全部账号且普通管理员仅管子树（结构化与 DDD 双策略一致）")
    @Test
    void rootsManageEveryoneAndManagersTheirSubtree() {
        List<AccountNode> nodes = List.of(
                manager(1L, "root", null, "SUPER_ADMIN", null),
                manager(2L, "east", 1L, "MANAGER_ROLE", Set.of(1L, 2L)),
                department(3L, "sales", 2L, "DEPT_ROLE", Set.of(1L)),
                manager(4L, "west", 1L, "MANAGER_ROLE", Set.of(3L)));
        AdminHierarchy tree = toHierarchy(nodes);
        assertThat(tree.violations()).isEmpty();
        assertThat(StructuredAdminHierarchyProcedures.findViolations(nodes, ROLES)).isEmpty();
        assertThat(tree.descendants(1L)).containsExactlyInAnyOrder(2L, 3L, 4L);
        assertThat(StructuredAdminHierarchyProcedures.descendantIds(nodes, 1L)).containsExactlyInAnyOrder(2L, 3L, 4L);
        for (long[] pair : new long[][] { { 1, 4 }, { 2, 3 }, { 2, 4 }, { 2, 1 }, { 3, 2 }, { 1, 1 } }) {
            assertThat(StructuredAdminHierarchyProcedures.manages(nodes, pair[0], pair[1]))
                    .isEqualTo(tree.manages(pair[0], pair[1]));
        }
        assertThat(tree.manages(1L, 4L)).isTrue();
        assertThat(tree.manages(2L, 3L)).isTrue();
        assertThat(tree.manages(2L, 4L)).isFalse();
        assertThat(tree.manages(2L, 1L)).isFalse();
        assertThat(tree.manages(3L, 2L)).isFalse();
        assertThat(tree.manages(1L, 1L)).isFalse();
    }
}
