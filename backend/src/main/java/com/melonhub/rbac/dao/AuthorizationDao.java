package com.melonhub.rbac.dao;

import com.melonhub.rbac.dao.Jpql.Where;

import com.melonhub.rbac.entity.ApplicationPermission;
import com.melonhub.rbac.entity.ApplicationApi;
import com.melonhub.rbac.entity.ApplicationAuditDepartment;
import com.melonhub.rbac.entity.AuthorizationConfiguration;
import com.melonhub.rbac.entity.ConsoleOperatorScope;
import com.melonhub.rbac.entity.GlobalRole;
import com.melonhub.rbac.entity.GlobalRoleGrant;
import com.melonhub.rbac.entity.GlobalRoleGovernance;
import com.melonhub.rbac.entity.RbacConstraint;
import com.melonhub.rbac.service.port.authorization.GovernanceStatus;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Repository;

@Repository
public class AuthorizationDao implements AuthorizationStore {
    @org.springframework.beans.factory.annotation.Autowired private com.melonhub.rbac.security.integrity.SignedRows signatures;
    @org.springframework.beans.factory.annotation.Autowired private RolePermissionIntegrity links;
    private final EntityManager em;

    public AuthorizationDao(EntityManager em) {
        this.em = em;
    }

    public void lockConfiguration() {
        em.find(AuthorizationConfiguration.class, 1, LockModeType.PESSIMISTIC_WRITE);
    }

    public Optional<ConsoleOperatorScope> consoleScope(long userId) {
        return Optional.ofNullable(em.find(ConsoleOperatorScope.class, userId));
    }

    @Override
    public void saveConsoleDepartments(long userId, Set<Long> departments) {
        ConsoleRecovery.protectUser(em, userId);
        em.merge(new ConsoleOperatorScope(userId, departments));
        em.flush();
    }

    public void saveConsoleScope(long userId, ConsoleOperatorScope.Kind kind, Long department, Long application) {
        if (kind != ConsoleOperatorScope.Kind.PLATFORM) ConsoleRecovery.protectUser(em, userId);
        em.merge(new ConsoleOperatorScope(userId, kind, department, application));
        em.flush();
    }

    public List<Long> auditDepartments(long userId, long applicationId) {
        return em.createQuery("""
                select a.departmentId from ApplicationAuditDepartment a
                where a.userId = :user and a.applicationId = :app order by a.departmentId""", Long.class)
                .setParameter("user", userId).setParameter("app", applicationId).getResultList();
    }

    /** 调用方持有用户行锁，按差异应用范围变更。 */
    public void saveAuditDepartments(long userId, long applicationId, Set<Long> departments) {
        HashSet<Long> remaining = new HashSet<>(departments);
        List<ApplicationAuditDepartment> current = em.createQuery("""
                select a from ApplicationAuditDepartment a
                where a.userId = :user and a.applicationId = :app""", ApplicationAuditDepartment.class)
                .setParameter("user", userId).setParameter("app", applicationId).getResultList();
        for (ApplicationAuditDepartment scope : current) {
            if (!remaining.remove(scope.departmentId())) em.remove(scope);
        }
        for (long departmentId : remaining.stream().sorted().toList()) {
            em.persist(new ApplicationAuditDepartment(userId, applicationId, departmentId));
        }
        em.flush();
    }

    public List<ApplicationPermission> permissions(long applicationId) {
        return em.createQuery("""
                select p from ApplicationPermission p where p.applicationId = :app
                order by p.sortOrder, p.id""", ApplicationPermission.class)
                .setParameter("app", applicationId).getResultList();
    }

    public List<ApplicationPermission> permissions(Set<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return em.createQuery("select p from ApplicationPermission p where p.id in :ids", ApplicationPermission.class)
                .setParameter("ids", ids).getResultList();
    }

    public Optional<ApplicationPermission> permission(long applicationId, String code) {
        return em.createQuery("select p from ApplicationPermission p where p.applicationId = :app and p.code = :code",
                        ApplicationPermission.class)
                .setParameter("app", applicationId).setParameter("code", code).getResultStream().findFirst();
    }

    public List<GlobalRole> roles() {
        List<GlobalRole> roles = em.createQuery("select r from GlobalRole r order by r.code", GlobalRole.class).getResultList();
        links.verify(roles);
        return roles;
    }

    /** 读取当前启用的某一关系范围约束。 */
    public List<RbacConstraint> constraints(ConstraintScope scope) {
        return em.createQuery("select c from RbacConstraint c where c.scope = :scope and c.enabled = true order by c.id",
                        RbacConstraint.class)
                .setParameter("scope", scope).getResultList();
    }

    public Optional<GlobalRole> role(long roleId) {
        Optional<GlobalRole> result = Optional.ofNullable(em.find(GlobalRole.class, roleId));
        result.ifPresent(role -> links.verify(List.of(role)));
        return result;
    }

    public List<GlobalRoleGrant> grants(long userId) {
        return em.createQuery("select g from GlobalRoleGrant g where g.userId = :user order by g.roleId", GlobalRoleGrant.class)
                .setParameter("user", userId).getResultList();
    }

    public Optional<GlobalRoleGrant> grant(long userId, long roleId) {
        return em.createQuery("select g from GlobalRoleGrant g where g.userId = :user and g.roleId = :role", GlobalRoleGrant.class)
                .setParameter("user", userId).setParameter("role", roleId).getResultStream().findFirst();
    }

    public Map<Long, Set<Long>> activeRoleIds(Set<Long> userIds) {
        if (userIds.isEmpty()) return Map.of();
        Map<Long, Set<Long>> result = new HashMap<>();
        Instant now = Instant.now();
        for (Tuple row : em.createQuery("""
                select g, u from GlobalRoleGrant g, User u
                where g.userId in :users and u.id = g.userId""", Tuple.class)
                .setParameter("users", userIds).getResultList()) {
            GlobalRoleGrant g = row.get(0, GlobalRoleGrant.class);
            if (row.get(1, com.melonhub.rbac.entity.User.class).isEnabled()
                    && (g.expiresAt() == null || g.expiresAt().isAfter(now))) {
                result.computeIfAbsent(g.userId(), key -> new HashSet<>()).add(g.roleId());
            }
        }
        return result;
    }

    public List<ActiveGrant> activeGrants(long userId, Instant now) {
        com.melonhub.rbac.entity.User user = em.find(com.melonhub.rbac.entity.User.class, userId);
        if (user == null || !user.isEnabled()) return List.of();
        return grants(userId).stream().filter(g -> g.expiresAt() == null || g.expiresAt().isAfter(now))
                .map(g -> new ActiveGrant(g.roleId(), g.expiresAt())).toList();
    }

    public Optional<GlobalRoleGovernance> governanceCase(long id, boolean lock) {
        return Optional.ofNullable(lock
                ? em.find(GlobalRoleGovernance.class, id, LockModeType.PESSIMISTIC_WRITE)
                : em.find(GlobalRoleGovernance.class, id));
    }

    public GovernancePage governanceCases(GovernanceStatus status, Set<Long> applications, int page, int size) {
        if (applications != null && applications.isEmpty()) return new GovernancePage(List.of(), 0);
        Where where = new Jpql.Where();
        if (status != null) where.and("g.status = ?", status);
        if (applications != null) {
            where.and("not exists (select 1 from GlobalRoleGovernance x join x.applicationIds app "
                    + "where x.id = g.id and app not in ?)", applications);
        }
        String source = "from GlobalRoleGovernance g" + where.text;
        long total = where.bind(em.createQuery("select count(g) " + source, Long.class)).getSingleResult();
        List<GlobalRoleGovernance> items = where.bind(em.createQuery("select g " + source + " order by g.id desc", GlobalRoleGovernance.class))
                .setFirstResult((int) Math.min(Integer.MAX_VALUE, (long) (page - 1) * size))
                .setMaxResults(size).getResultList();
        return new GovernancePage(items, total);
    }

    public boolean applicationEnabled(long applicationId) {
        return !em.createQuery("select a.id from Application a where a.id = :id and a.enabled = true", Long.class)
                .setParameter("id", applicationId).getResultList().isEmpty();
    }

    public Optional<Long> applicationId(String code) {
        return em.createQuery("select a.id from Application a where a.code = :code", Long.class)
                .setParameter("code", code).getResultStream().findFirst();
    }

    public List<ApplicationApi> operations(long app) {
        return em.createQuery("select a from ApplicationApi a where a.applicationId = :app order by a.code", ApplicationApi.class)
                .setParameter("app", app).getResultList();
    }

    public Optional<ApplicationApi> operation(long app, long id) {
        return em.createQuery("select a from ApplicationApi a where a.applicationId = :app and a.id = :id", ApplicationApi.class)
                .setParameter("app", app).setParameter("id", id).getResultStream().findFirst();
    }

    public Optional<ApplicationApi> operation(long app, String code) {
        return em.createQuery("select a from ApplicationApi a where a.applicationId = :app and a.code = :code", ApplicationApi.class)
                .setParameter("app", app).setParameter("code", code).getResultStream().findFirst();
    }

    public void save(Object entity, boolean created) {
        if (!created && entity instanceof GlobalRoleGrant grant && grant.expiresAt() != null) {
            ConsoleRecovery.protectGrant(em, grant);
        }
        Object managed = entity;
        if (created) em.persist(entity);
        else if (!em.contains(entity)) managed = em.merge(entity);
        em.flush();
        if (managed instanceof GlobalRole role) links.seal(role);
        if (created && (managed instanceof GlobalRoleGrant || managed instanceof RbacConstraint)) {
            signatures.beforeWrite(managed);
            em.flush();
        }
    }

    public void saveNewBatch(List<?> entities) {
        entities.forEach(item -> save(item, true));
    }

    public void delete(Object entity) {
        if (entity instanceof GlobalRoleGrant grant) ConsoleRecovery.protectGrant(em, grant);
        em.remove(em.contains(entity) ? entity : em.merge(entity));
        em.flush();
    }
}
