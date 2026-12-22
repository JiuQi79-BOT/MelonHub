package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy.AdminNode;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy;
import com.melonhub.rbac.service.ddd.domain.value.AdminScope;
import com.melonhub.rbac.service.structured.admin.StructuredAdminHierarchyProcedures;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R19（见 doc/requirements.md）。同时校验 DDD 聚合根 AdminHierarchy 与结构化过程集 StructuredAdminHierarchyProcedures 的一致性。 */
abstract class R19_AdminTreeUnitFixture {
    static final Map<String, Set<String>> ROLES = Map.of(
            "SUPER_ADMIN", Set.of("org.view", "authorization.view", "authorization.assign", "account.manage", "role.manage"),
            "MANAGER_ROLE", Set.of("org.view", "authorization.view", "authorization.assign", "account.manage"),
            "DEPT_ROLE", Set.of("org.view", "authorization.view", "authorization.assign"));

    static AccountNode manager(long id, String name, Long parentId, String role, Set<Long> departments) {
        return new AccountNode(id, name, parentId, "MANAGER", role, true, departments == null, departments == null ? Set.of() : departments, true, Set.of());
    }

    static AccountNode department(long id, String name, Long parentId, String role, Set<Long> departments) {
        return new AccountNode(id, name, parentId, "DEPARTMENT", role, true, false, departments, true, Set.of());
    }

    static AdminHierarchy toHierarchy(List<AccountNode> nodes) {
        List<AdminNode> domainNodes = nodes.stream()
                .map(n -> new AdminHierarchy.AdminNode(n.id(), n.username(), n.parentId(), n.kind(), n.role(), n.enabled(),
                        new AdminScope(n.allDepartments(), n.departments(), n.allApplications(), n.applications())))
                .toList();
        return new AdminHierarchy(domainNodes, ROLES);
    }

}
