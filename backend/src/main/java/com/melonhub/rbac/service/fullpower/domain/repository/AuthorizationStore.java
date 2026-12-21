package com.melonhub.rbac.service.fullpower.domain.repository;

import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceStatus;
import com.melonhub.rbac.service.fullpower.domain.model.ApplicationApi;
import com.melonhub.rbac.service.fullpower.domain.model.ApplicationPermission;
import com.melonhub.rbac.service.fullpower.domain.model.ConsoleOperatorScope;
import com.melonhub.rbac.service.fullpower.domain.model.GlobalRole;
import com.melonhub.rbac.service.fullpower.domain.model.GlobalRoleGovernance;
import com.melonhub.rbac.service.fullpower.domain.model.GlobalRoleGrant;
import com.melonhub.rbac.service.fullpower.domain.model.RbacConstraint;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;

/** 统一授权配置、授权有效期及治理记录的持久化入口。配置变更使用调用方的事务。 */
public interface AuthorizationStore {
    record ActiveGrant(long roleId, Instant expiresAt) {}
    record GovernancePage(List<GlobalRoleGovernance> items, long total) {}

    void lockConfiguration();
    Optional<ConsoleOperatorScope> consoleScope(long userId);
    void saveConsoleScope(long userId, ConsoleOperatorScope.Kind kind, Long department, Long application);
    void saveConsoleDepartments(long userId, Set<Long> departments);
    List<Long> auditDepartments(long userId, long applicationId);
    void saveAuditDepartments(long userId, long applicationId, Set<Long> departments);
    List<ApplicationPermission> permissions(long applicationId);
    List<ApplicationPermission> permissions(Set<Long> ids);
    Optional<ApplicationPermission> permission(long applicationId, String code);
    List<GlobalRole> roles();
    Optional<GlobalRole> role(long roleId);
    List<GlobalRoleGrant> grants(long userId);
    Optional<GlobalRoleGrant> grant(long userId, long roleId);
    List<RbacConstraint> constraints(ConstraintScope scope);
    Map<Long, Set<Long>> activeRoleIds(Set<Long> userIds);
    List<ActiveGrant> activeGrants(long userId, Instant now);
    Optional<GlobalRoleGovernance> governanceCase(long id, boolean lock);
    GovernancePage governanceCases(GovernanceStatus status, Set<Long> applications, int page, int size);
    boolean applicationEnabled(long applicationId);
    Optional<Long> applicationId(String code);
    List<ApplicationApi> operations(long app);
    Optional<ApplicationApi> operation(long app, long id);
    Optional<ApplicationApi> operation(long app, String code);
    void save(Object entity, boolean created);
    void saveNewBatch(List<?> entities);
    void delete(Object entity);
}
