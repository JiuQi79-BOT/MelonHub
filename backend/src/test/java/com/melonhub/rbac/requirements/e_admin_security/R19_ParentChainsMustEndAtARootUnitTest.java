package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.structured.admin.StructuredAdminHierarchyProcedures;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R19 独立用例。 */
class R19_ParentChainsMustEndAtARootUnitTest extends R19_AdminTreeUnitFixture {
    @DisplayName("R19 管理员上下级链不得成环且须终止于根节点（结构化与 DDD 双策略一致）")
    @Test
    void parentChainsMustEndAtARoot() {
        List<AccountNode> nodes = List.of(
                manager(12L, "a", 13L, "DEPT_ROLE", null),
                manager(13L, "b", 12L, "DEPT_ROLE", null),
                manager(14L, "orphan", 15L, "DEPT_ROLE", null));
        List<String> dddViolations = toHierarchy(nodes).violations();
        List<String> structuredViolations = StructuredAdminHierarchyProcedures.findViolations(nodes, ROLES);
        assertThat(dddViolations).isEqualTo(structuredViolations)
                .contains("a：上级关系形成循环", "b：上级关系形成循环", "orphan：上级管理员不存在");
    }
}
