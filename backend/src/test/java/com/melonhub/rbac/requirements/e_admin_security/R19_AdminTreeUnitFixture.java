package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.dao.AuthDao.AccountNode;
import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy;
import com.melonhub.rbac.service.ddd.domain.model.AdminHierarchy.AdminNode;
import com.melonhub.rbac.service.ddd.domain.value.AdminScope;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 对应需求：R19（见 doc/requirements.md）。同时校验 DDD 聚合根 AdminHierarchy 与结构化过程集 StructuredAdminHierarchyProcedures 的一致性。 */
abstract class R19_AdminTreeUnitFixture {
    protected static final Map<String, Set<String>> ROLES = Map.of(
            "SUPER_ADMIN", Set.of("org.view", "authorization.view", "authorization.assign", "account.manage", "role.manage"),
            "MANAGER_ROLE", Set.of("org.view", "authorization.view", "authorization.assign", "account.manage"),
            "DEPT_ROLE", Set.of("org.view", "authorization.view", "authorization.assign"));

    protected static final List<AccountNode> VALID_TREE = List.of(
            manager(1L, "root", null, "SUPER_ADMIN", null),
            manager(2L, "east", 1L, "MANAGER_ROLE", Set.of(1L, 2L)),
            department(3L, "sales", 2L, "DEPT_ROLE", Set.of(1L)),
            manager(4L, "west", 1L, "MANAGER_ROLE", Set.of(3L)));

    protected static final List<AccountNode> OVER_DELEGATED = List.of(
            manager(1L, "root", null, "SUPER_ADMIN", null),
            manager(2L, "east", 1L, "MANAGER_ROLE", Set.of(1L, 2L)),
            department(5L, "wide", 2L, "DEPT_ROLE", Set.of(1L, 3L)),
            manager(6L, "everywhere", 2L, "DEPT_ROLE", null),
            manager(7L, "stronger", 2L, "SUPER_ADMIN", Set.of(1L)));

    protected static final List<AccountNode> INVALID_DEPARTMENT_LEAVES = List.of(
            manager(1L, "root", null, "SUPER_ADMIN", null),
            department(8L, "unlimited", 1L, "DEPT_ROLE", Set.of()),
            department(9L, "delegating", 1L, "MANAGER_ROLE", Set.of(1L)),
            department(10L, "parent", 1L, "DEPT_ROLE", Set.of(1L)),
            department(11L, "child", 10L, "DEPT_ROLE", Set.of(1L)));

    protected static final List<AccountNode> ORPHAN_AND_CYCLE = List.of(
            manager(12L, "a", 13L, "DEPT_ROLE", null),
            manager(13L, "b", 12L, "DEPT_ROLE", null),
            manager(14L, "orphan", 15L, "DEPT_ROLE", null));

    protected static final long[][] MANAGEMENT_BOUNDARIES = {{1, 4}, {2, 3}, {2, 4}, {2, 1}, {3, 2}, {1, 1}};

    protected static AccountNode manager(long id, String name, Long parentId, String role, Set<Long> departments) {
        return new AccountNode(id, name, parentId, "MANAGER", role, true, departments == null, departments == null ? Set.of() : departments, true, Set.of());
    }

    protected static AccountNode department(long id, String name, Long parentId, String role, Set<Long> departments) {
        return new AccountNode(id, name, parentId, "DEPARTMENT", role, true, false, departments, true, Set.of());
    }

    protected static AdminHierarchy toHierarchy(List<AccountNode> nodes) {
        List<AdminNode> domainNodes = nodes.stream()
                .map(n -> new AdminHierarchy.AdminNode(n.id(), n.username(), n.parentId(), n.kind(), n.role(), n.enabled(),
                        new AdminScope(n.allDepartments(), n.departments(), n.allApplications(), n.applications())))
                .toList();
        return new AdminHierarchy(domainNodes, ROLES);
    }
}
