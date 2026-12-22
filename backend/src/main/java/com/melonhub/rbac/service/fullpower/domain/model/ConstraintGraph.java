package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.port.constraint.ConstraintContext;
import com.melonhub.rbac.service.port.constraint.ConstraintRepository.Links;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.fullpower.domain.value.DomainException;
import java.util.*;
import com.melonhub.rbac.service.fullpower.domain.collaboration.ConstraintDependencies;

/**
 * 一次操作内的静态角色关系。授权约束检查显式配置及沿角色继承取得的项，
 * 不将登录路径上由页面或按钮自动推导的节点计入基数。
 */
public final class ConstraintGraph {
    private final Map<Long, Links> roles;
    private final Map<Long, Set<Long>> children = new HashMap<>();

    public ConstraintGraph(ConstraintDependencies dependencies, Long changed, Links candidate) {
        this.roles = new HashMap<>(dependencies.repository().roleLinks());
        if (changed != null) roles.put(changed, candidate);
        roles.forEach((child, links) -> links.parents().forEach(parent ->
                children.computeIfAbsent(parent, key -> new HashSet<>()).add(child)));
    }

    /** 从多条路径抵达的角色和权限按标识去重，避免菱形继承重复计数。 */
    public Set<Long> ancestors(Set<Long> assigned) {
        return traverse(assigned, true);
    }

    public Set<Long> descendants(Set<Long> parents) {
        return traverse(parents, false);
    }

    private Set<Long> traverse(Set<Long> roots, boolean upward) {
        Set<Long> result = new HashSet<>();
        Deque<Long> pending = new ArrayDeque<>(roots);
        while (!pending.isEmpty()) {
            Long id = pending.removeFirst();
            if (!result.add(id)) continue;
            Links links = roles.get(id);
            if (links == null) throw DomainException.missing("角色不存在");
            pending.addAll(upward ? links.parents() : children.getOrDefault(id, Set.of()));
        }
        return Set.copyOf(result);
    }

    public Set<Long> permissions(long id) {
        Set<Long> result = new HashSet<>();
        for (Long role : ancestors(Set.of(id))) result.addAll(roles.get(role).permissions());
        return Set.copyOf(result);
    }

    public Set<Long> rolesInApplication(Set<Long> allowed) {
        Set<Long> roots = new HashSet<>();
        roles.forEach((id, links) -> {
            if (!Collections.disjoint(links.permissions(), allowed)) roots.add(id);
        });
        return descendants(roots);
    }

    /** 按应用裁剪完整关系。全局规则始终使用裁剪前的快照。 */
    public ConstraintContext project(ConstraintScope scope, ConstraintContext state, long app, Set<Long> allowed) {
        boolean user = scope == ConstraintScope.USER_ROLE;
        Set<Long> values = new HashSet<>(user ? state.roleIds() : state.permissionIds());
        values.retainAll(user ? rolesInApplication(allowed) : allowed);
        return new ConstraintContext(state.userId(), state.roleId(), user ? Set.copyOf(values) : Set.of(),
                user ? Set.of() : Set.copyOf(values), app, state.operation());
    }
}
