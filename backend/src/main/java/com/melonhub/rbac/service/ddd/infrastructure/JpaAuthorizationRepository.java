package com.melonhub.rbac.service.ddd.infrastructure;

import com.melonhub.rbac.service.port.authorization.GovernanceStatus;
import com.melonhub.rbac.service.ddd.domain.model.ApplicationApi;
import com.melonhub.rbac.service.ddd.domain.model.ApplicationPermission;
import com.melonhub.rbac.service.ddd.domain.model.ConsoleOperatorScope;
import com.melonhub.rbac.service.ddd.domain.model.GlobalRole;
import com.melonhub.rbac.service.ddd.domain.model.GlobalRoleGovernance;
import com.melonhub.rbac.service.ddd.domain.model.GlobalRoleGrant;
import com.melonhub.rbac.service.ddd.domain.model.RbacConstraint;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.ddd.domain.repository.AuthorizationStore;

@org.springframework.stereotype.Repository
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class JpaAuthorizationRepository implements AuthorizationStore {
    private final com.melonhub.rbac.dao.AuthorizationStore delegate;

    public JpaAuthorizationRepository(com.melonhub.rbac.dao.AuthorizationStore delegate) {
        this.delegate = delegate;
    }

    @Override
    public void lockConfiguration() {
        delegate.lockConfiguration();
    }

    @Override
    public Optional<ConsoleOperatorScope> consoleScope(long userId) {
        return delegate.consoleScope(userId).map(JpaAuthorizationRepository::model);
    }

    @Override
    public void saveConsoleScope(long userId, ConsoleOperatorScope.Kind kind, Long department, Long application) {
        delegate.saveConsoleScope(userId, com.melonhub.rbac.entity.ConsoleOperatorScope.Kind.valueOf(kind.name()), department, application);
    }

    @Override
    public void saveConsoleDepartments(long userId, Set<Long> departments) {
        delegate.saveConsoleDepartments(userId, departments);
    }

    @Override
    public List<Long> auditDepartments(long userId, long applicationId) {
        return delegate.auditDepartments(userId, applicationId);
    }

    @Override
    public void saveAuditDepartments(long userId, long applicationId, Set<Long> departments) {
        delegate.saveAuditDepartments(userId, applicationId, departments);
    }

    @Override
    public List<ApplicationPermission> permissions(long applicationId) {
        return delegate.permissions(applicationId).stream().map(JpaAuthorizationRepository::model).toList();
    }

    @Override
    public List<ApplicationPermission> permissions(Set<Long> ids) {
        return delegate.permissions(ids).stream().map(JpaAuthorizationRepository::model).toList();
    }

    @Override
    public Optional<ApplicationPermission> permission(long applicationId, String code) {
        return delegate.permission(applicationId, code).map(JpaAuthorizationRepository::model);
    }

    @Override
    public List<GlobalRole> roles() {
        return delegate.roles().stream().map(JpaAuthorizationRepository::model).toList();
    }

    @Override
    public Optional<GlobalRole> role(long roleId) {
        return delegate.role(roleId).map(JpaAuthorizationRepository::model);
    }

    @Override
    public List<GlobalRoleGrant> grants(long userId) {
        return delegate.grants(userId).stream().map(JpaAuthorizationRepository::model).toList();
    }

    @Override
    public Optional<GlobalRoleGrant> grant(long userId, long roleId) {
        return delegate.grant(userId, roleId).map(JpaAuthorizationRepository::model);
    }

    @Override
    public List<RbacConstraint> constraints(ConstraintScope scope) {
        return delegate.constraints(scope).stream().map(JpaAuthorizationRepository::model).toList();
    }

    @Override
    public Map<Long, Set<Long>> activeRoleIds(Set<Long> userIds) {
        return delegate.activeRoleIds(userIds);
    }

    @Override
    public List<ActiveGrant> activeGrants(long userId, Instant now) {
        return delegate.activeGrants(userId, now).stream().map(item -> new ActiveGrant(item.roleId(), item.expiresAt())).toList();
    }

    @Override
    public Optional<GlobalRoleGovernance> governanceCase(long id, boolean lock) {
        return delegate.governanceCase(id, lock).map(JpaAuthorizationRepository::model);
    }

    @Override
    public GovernancePage governanceCases(GovernanceStatus status, Set<Long> applications, int page, int size) {
        com.melonhub.rbac.dao.AuthorizationStore.GovernancePage result = delegate.governanceCases(status, applications, page, size);
        return new GovernancePage(result.items().stream().map(JpaAuthorizationRepository::model).toList(), result.total());
    }

    @Override
    public boolean applicationEnabled(long applicationId) {
        return delegate.applicationEnabled(applicationId);
    }

    @Override
    public Optional<Long> applicationId(String code) {
        return delegate.applicationId(code);
    }

    @Override
    public List<ApplicationApi> operations(long app) {
        return delegate.operations(app).stream().map(JpaAuthorizationRepository::model).toList();
    }

    @Override
    public Optional<ApplicationApi> operation(long app, long id) {
        return delegate.operation(app, id).map(JpaAuthorizationRepository::model);
    }

    @Override
    public Optional<ApplicationApi> operation(long app, String code) {
        return delegate.operation(app, code).map(JpaAuthorizationRepository::model);
    }

    @Override
    public void save(Object value, boolean created) {
        if (value instanceof GlobalRole item) {
            com.melonhub.rbac.entity.GlobalRole row = entity(item);
            delegate.save(row, created);
            item.setId(row.getId());
            return;
        }
        if (value instanceof GlobalRoleGrant item) {
            com.melonhub.rbac.entity.GlobalRoleGrant row = entity(item);
            delegate.save(row, created);
            item.setId(row.getId());
            return;
        }
        if (value instanceof ApplicationPermission item) {
            com.melonhub.rbac.entity.ApplicationPermission row = entity(item);
            delegate.save(row, created);
            item.setId(row.getId());
            return;
        }
        if (value instanceof ApplicationApi item) {
            com.melonhub.rbac.entity.ApplicationApi row = entity(item);
            delegate.save(row, created);
            item.setId(row.getId());
            return;
        }
        if (value instanceof GlobalRoleGovernance item) {
            com.melonhub.rbac.entity.GlobalRoleGovernance row = entity(item);
            delegate.save(row, created);
            item.setId(row.getId());
            return;
        }
        if (value instanceof RbacConstraint item) {
            com.melonhub.rbac.entity.RbacConstraint row = entity(item);
            delegate.save(row, created);
            item.setId(row.getId());
            return;
        }
        throw new IllegalArgumentException("未知授权记录");
    }

    @Override
    public void delete(Object value) {
        if (value instanceof GlobalRole item) { delegate.delete(entity(item)); return; }
        if (value instanceof GlobalRoleGrant item) { delegate.delete(entity(item)); return; }
        if (value instanceof ApplicationPermission item) { delegate.delete(entity(item)); return; }
        if (value instanceof ApplicationApi item) { delegate.delete(entity(item)); return; }
        if (value instanceof GlobalRoleGovernance item) { delegate.delete(entity(item)); return; }
        if (value instanceof RbacConstraint item) { delegate.delete(entity(item)); return; }
        throw new IllegalArgumentException("未知授权记录");
    }

    @Override
    public void saveNewBatch(List<?> values) {
        values.forEach(item -> save(item, true));
    }

    private static GlobalRole model(com.melonhub.rbac.entity.GlobalRole row) {
        return new GlobalRole(
                row.getId(),
                row.getCode(),
                row.getName(),
                row.getDescription(),
                row.isEnabled(),
                new java.util.HashSet<>(row.getParentIds()),
                new java.util.HashSet<>(row.getPermissionIds()));
    }

    private static com.melonhub.rbac.entity.GlobalRole entity(GlobalRole row) {
        return new com.melonhub.rbac.entity.GlobalRole(
                row.getId(),
                row.getCode(),
                row.getName(),
                row.getDescription(),
                row.isEnabled(),
                new java.util.HashSet<>(row.getParentIds()),
                new java.util.HashSet<>(row.getPermissionIds()));
    }

    private static GlobalRoleGrant model(com.melonhub.rbac.entity.GlobalRoleGrant row) {
        return new GlobalRoleGrant(
                row.getId(),
                row.getUserId(),
                row.getRoleId(),
                row.getGrantId(),
                row.getGrantedBy(),
                row.getExpiresAt(),
                row.getSignature());
    }

    private static com.melonhub.rbac.entity.GlobalRoleGrant entity(GlobalRoleGrant row) {
        return new com.melonhub.rbac.entity.GlobalRoleGrant(
                row.getId(),
                row.getUserId(),
                row.getRoleId(),
                row.getGrantId(),
                row.getGrantedBy(),
                row.getExpiresAt(),
                row.getSignature());
    }

    private static ApplicationPermission model(com.melonhub.rbac.entity.ApplicationPermission row) {
        return new ApplicationPermission(
                row.getId(),
                row.getApplicationId(),
                row.getParentId(),
                row.getCode(),
                row.getName(),
                ApplicationPermission.Kind.valueOf(row.getKind().name()),
                row.getRoute(),
                row.getSortOrder(),
                row.isEnabled());
    }

    private static com.melonhub.rbac.entity.ApplicationPermission entity(ApplicationPermission row) {
        return new com.melonhub.rbac.entity.ApplicationPermission(
                row.getId(),
                row.getApplicationId(),
                row.getParentId(),
                row.getCode(),
                row.getName(),
                com.melonhub.rbac.entity.ApplicationPermission.Kind.valueOf(row.getKind().name()),
                row.getRoute(),
                row.getSortOrder(),
                row.isEnabled());
    }

    private static ApplicationApi model(com.melonhub.rbac.entity.ApplicationApi row) {
        return new ApplicationApi(
                row.getId(),
                row.getApplicationId(),
                row.getCode(),
                row.getName(),
                row.getMethod(),
                row.getRoute(),
                row.getRouteKey(),
                row.getAuthorityCode(),
                row.isEnabled(),
                row.getVersion(),
                new java.util.HashSet<>(row.getPermissionIds()));
    }

    private static com.melonhub.rbac.entity.ApplicationApi entity(ApplicationApi row) {
        return new com.melonhub.rbac.entity.ApplicationApi(
                row.getId(),
                row.getApplicationId(),
                row.getCode(),
                row.getName(),
                row.getMethod(),
                row.getRoute(),
                row.getRouteKey(),
                row.getAuthorityCode(),
                row.isEnabled(),
                row.getVersion(),
                new java.util.HashSet<>(row.getPermissionIds()));
    }

    private static ConsoleOperatorScope model(com.melonhub.rbac.entity.ConsoleOperatorScope row) {
        return new ConsoleOperatorScope(
                row.getUserId(),
                ConsoleOperatorScope.Kind.valueOf(row.getScopeKind().name()),
                row.getDepartmentId(),
                row.getApplicationId(),
                row.getDepartmentIds());
    }

    private static com.melonhub.rbac.entity.ConsoleOperatorScope entity(ConsoleOperatorScope row) {
        return new com.melonhub.rbac.entity.ConsoleOperatorScope(
                row.getUserId(),
                com.melonhub.rbac.entity.ConsoleOperatorScope.Kind.valueOf(row.getScopeKind().name()),
                row.getDepartmentId(),
                row.getApplicationId(),
                row.getDepartmentIds());
    }

    private static GlobalRoleGovernance model(com.melonhub.rbac.entity.GlobalRoleGovernance row) {
        return new GlobalRoleGovernance(
                row.getId(),
                row.getKind(),
                row.getStatus(),
                row.getUserId(),
                row.getRoleId(),
                row.getRoleCode(),
                row.getSourceApplicationId(),
                row.getReason(),
                row.getDurationDays(),
                row.getGrantId(),
                row.getExpiresAt(),
                row.getOpenedBy(),
                row.getOpenedAt(),
                row.getDecidedBy(),
                row.getDecidedAt(),
                row.getDecisionComment(),
                row.getOpenSlot(),
                new java.util.HashSet<>(row.getApplicationIds()));
    }

    private static com.melonhub.rbac.entity.GlobalRoleGovernance entity(GlobalRoleGovernance row) {
        return new com.melonhub.rbac.entity.GlobalRoleGovernance(
                row.getId(),
                row.getKind(),
                row.getStatus(),
                row.getUserId(),
                row.getRoleId(),
                row.getRoleCode(),
                row.getSourceApplicationId(),
                row.getReason(),
                row.getDurationDays(),
                row.getGrantId(),
                row.getExpiresAt(),
                row.getOpenedBy(),
                row.getOpenedAt(),
                row.getDecidedBy(),
                row.getDecidedAt(),
                row.getDecisionComment(),
                row.getOpenSlot(),
                new java.util.HashSet<>(row.getApplicationIds()));
    }

    private static RbacConstraint model(com.melonhub.rbac.entity.RbacConstraint row) {
        return new RbacConstraint(
                row.getId(),
                row.getScope(),
                row.type(),
                row.getParams(),
                row.isEnabled());
    }

    private static com.melonhub.rbac.entity.RbacConstraint entity(RbacConstraint row) {
        return new com.melonhub.rbac.entity.RbacConstraint(
                row.getId(),
                row.getScope(),
                row.type().value(),
                row.getParams(),
                row.isEnabled(), null);
    }
}
