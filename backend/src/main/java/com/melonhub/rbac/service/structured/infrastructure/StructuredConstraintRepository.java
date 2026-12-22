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

    @Override
    public Map<Long, Links> roleLinks() {
        return dao.roles().stream().collect(Collectors.toMap(GlobalRole::id,
                role -> new Links(Set.copyOf(role.parentIds()), Set.copyOf(role.permissionIds()))));
    }

    @Override
    public Set<Long> applicationPermissions(long app) {
        return dao.permissions(app).stream().map(ApplicationPermission::id).collect(Collectors.toSet());
    }

    /** 只加载本次变动波及的用户，再取得这些用户完整的有效授予。 */
    @Override
    public Map<Long, Set<Long>> holders(Set<Long> affectedRoles) {
        if (affectedRoles.isEmpty()) return Map.of();
        List<Long> users = em.createQuery("""
                select distinct g.userId from GlobalRoleGrant g
                where g.roleId in :roles and (g.expiresAt is null or g.expiresAt > :now)
                """, Long.class).setParameter("roles", affectedRoles)
                .setParameter("now", java.time.Instant.now()).getResultList();
        return dao.activeRoleIds(new HashSet<>(users));
    }
}
