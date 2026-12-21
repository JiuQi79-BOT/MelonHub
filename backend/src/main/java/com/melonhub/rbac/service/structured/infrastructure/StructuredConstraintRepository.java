package com.melonhub.rbac.service.structured.infrastructure;

import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.entity.*;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.port.constraint.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import java.util.stream.Collectors;

/** 约束快照来自同一业务事务，装载实体也执行签名校验。 */
@org.springframework.stereotype.Repository
@lombok.RequiredArgsConstructor
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredConstraintRepository implements ConstraintRepository {
    private final AuthorizationDao dao;
    private final EntityManager em;
    public void lock() { dao.lockConfiguration(); }
    public List<ConstraintDefinition> all() {
        return em.createQuery("select c from RbacConstraint c order by c.id", RbacConstraint.class)
                .getResultList().stream().map(this::view).toList();
    }

    private ConstraintDefinition view(RbacConstraint c) {
        return new ConstraintDefinition(c.id(), c.scope(), c.type(), c.params(), c.enabled());
    }

    public ConstraintDefinition save(ConstraintDefinition d) {
        RbacConstraint row = d.id() == 0 ? new RbacConstraint() : find(d.id());
        row.configure(d.scope(), d.type(), d.params(), d.enabled());
        dao.save(row, d.id() == 0);
        return view(row);
    }

    public void delete(long id) { dao.delete(find(id)); }

    private RbacConstraint find(long id) {
        return Optional.ofNullable(em.find(RbacConstraint.class, id)).orElseThrow(() -> ApiException.missing("约束不存在"));
    }

    public Set<Long> roles(long user) {
        return dao.activeRoleIds(Set.of(user)).getOrDefault(user, Set.of());
    }

    public Set<Long> permissions(long role) {
        return dao.role(role).orElseThrow(() -> ApiException.missing("角色不存在")).permissionIds();
    }

    public Set<Long> filter(ConstraintScope scope, Set<Long> values, long applicationId) {
        if (applicationId == 0 || values.isEmpty()) return values;
        Set<Long> allowed = dao.permissions(applicationId).stream().map(ApplicationPermission::id).collect(Collectors.toSet());
        if (scope == ConstraintScope.ROLE_PERMISSION) return values.stream().filter(allowed::contains).collect(Collectors.toSet());
        List<GlobalRole> graph = dao.roles();
        Set<Long> matches = new HashSet<>();
        int size;
        do {
            size = matches.size();
            for (GlobalRole role : graph) {
                if (!Collections.disjoint(role.permissionIds(), allowed) || !Collections.disjoint(role.parentIds(), matches))
                    matches.add(role.id());
            }
        } while (size != matches.size());
        matches.retainAll(values);
        return matches;
    }

    @Override
    public List<Sample> samples(long app) {
        Set<Long> allowed = dao.permissions(app).stream().map(ApplicationPermission::id).collect(Collectors.toSet());
        List<GlobalRole> roles = dao.roles();
        Set<Long> affected = filter(ConstraintScope.USER_ROLE,
                roles.stream().map(GlobalRole::id).collect(Collectors.toSet()), app);
        List<Sample> result = new ArrayList<>();
        for (GlobalRole role : roles) {
            if (affected.contains(role.id())) result.add(sample(ConstraintScope.ROLE_PERMISSION, role.id(),
                    role.permissionIds(), allowed, app));
        }
        Map<Long, Set<Long>> grants = new HashMap<>();
        java.time.Instant now = java.time.Instant.now();
        for (GlobalRoleGrant grant : em.createQuery("select g from GlobalRoleGrant g", GlobalRoleGrant.class).getResultList()) {
            if (grant.expiresAt() == null || grant.expiresAt().isAfter(now))
                grants.computeIfAbsent(grant.userId(), ignored -> new HashSet<>()).add(grant.roleId());
        }
        grants.forEach((id, ids) -> {
            if (!Collections.disjoint(ids, affected)) result.add(sample(ConstraintScope.USER_ROLE, id, ids, affected, app));
        });
        return result;
    }

    private Sample sample(ConstraintScope scope, long id, Set<Long> ids, Set<Long> allowed, long app) {
        Set<Long> scoped = new HashSet<>(ids);
        scoped.retainAll(allowed);
        boolean user = scope == ConstraintScope.USER_ROLE;
        java.util.function.Function<Set<Long>, ConstraintContext> view = values -> new ConstraintContext(
                user ? id : 0, user ? 0 : id, user ? values : Set.of(), user ? Set.of() : values, app, "status");
        return new Sample(scope, view.apply(Set.copyOf(ids)), view.apply(Set.copyOf(scoped)));
    }
}
