package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.structured.admin.StructuredAdminHierarchyProcedures;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R19_ParentChainsMustEndAtARootUnitTest extends R19_AdminTreeUnitFixture {
    @DisplayName("R19 管理员上下级链不得成环且须终止于根节点（结构化与 DDD 双策略一致）")
    @Test void parentChainsMustEndAtARoot() {
        List<AccountNode> nodes = ORPHAN_AND_CYCLE;
        List<String> dddViolations = toHierarchy(nodes).violations();
        List<String> structuredViolations = StructuredAdminHierarchyProcedures.findViolations(nodes, ROLES);
        assertThat(dddViolations).isEqualTo(structuredViolations)
                .contains("a：上级关系形成循环", "b：上级关系形成循环", "orphan：上级管理员不存在");
    }
}
