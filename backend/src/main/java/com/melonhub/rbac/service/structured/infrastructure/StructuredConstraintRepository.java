package com.melonhub.rbac.service.structured.infrastructure;

import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.entity.*;
import com.melonhub.rbac.exception.ApiException;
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

    public Set<Long> roles(long user, long dept, long app) {
        if (dept == 0) return dao.activeRoleIds(Set.of(user)).getOrDefault(user, Set.of());
        return new HashSet<>(em.createQuery("""
                select r.role.id from UserRole r where r.user.id=:user and r.departmentId=:dept and r.applicationId=:app
                and (r.expiresAt is null or r.expiresAt > current_timestamp)""", Long.class)
                .setParameter("user", user).setParameter("app", app).setParameter("dept", dept).getResultList());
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

    public boolean matches(long user, long role, String grantId) {
        UserRole row = em.find(UserRole.class, new UserRoleId(user, role));
        return row != null && (grantId == null || grantId.equals(row.getGrantId()));
    }
}
