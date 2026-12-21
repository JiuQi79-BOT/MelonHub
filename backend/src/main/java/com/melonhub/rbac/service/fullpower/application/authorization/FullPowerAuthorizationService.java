package com.melonhub.rbac.service.fullpower.application.authorization;

import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Grant;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalDecisionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalGovernanceView;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalRequestInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalReviewInput;
import com.melonhub.rbac.service.port.authorization.GovernanceStatus;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Role;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.ApplicationCaller;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 全局角色、授予和审批。 Legacy isolation domains use their existing use cases. */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
@Transactional(readOnly = true)
public class FullPowerAuthorizationService implements AuthorizationUseCase {
    private final AuthorizationCatalogService catalog;

    public FullPowerAuthorizationService(AuthorizationCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public boolean isConsoleApplication(long applicationId) {
        return catalog.isConsoleApplication(applicationId);
    }

    @Override
    public List<Permission> permissions(long applicationId) {
        return catalog.permissions(applicationId);
    }

    @Override
    @Transactional
    public Permission savePermission(long applicationId, Long id, PermissionInput input, String actor) {
        return catalog.savePermission(applicationId, id, input, actor);
    }

    @Override
    @Transactional
    public void deletePermission(long applicationId, long id, String actor) {
        catalog.deletePermission(applicationId, id, actor);
    }

    @Override
    public List<Role> roles() {
        return catalog.roles();
    }

    @Override
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor) {
        return catalog.saveRole(id, input, actor);
    }

    @Override
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor, AdminPrincipal admin) {
        return catalog.saveRole(id, input, actor, admin);
    }

    @Override
    @Transactional
    public void deleteRole(long roleId, AdminPrincipal admin) {
        catalog.deleteRole(roleId, admin);
    }

    @Override
    public List<Grant> grants(long userId) {
        return catalog.grants(userId);
    }

    @Override
    @Transactional
    public Grant grant(long userId, long roleId, GrantInput input, String actor) {
        return catalog.grant(userId, roleId, input, actor);
    }

    @Override
    @Transactional
    public Grant grant(long userId, long roleId, GrantInput input, String actor, AdminPrincipal admin) {
        return catalog.grant(userId, roleId, input, actor, admin);
    }

    @Override
    @Transactional
    public void revoke(long userId, long roleId, AdminPrincipal admin) {
        catalog.revoke(userId, roleId, admin);
    }

    @Override
    @Transactional
    public void saveConsoleScope(long userId, ConsoleScopeInput input, String actor) {
        catalog.saveConsoleScope(userId, input, actor);
    }

    @Override
    public ConsoleScopeInput consoleScope(long userId) {
        return catalog.consoleScope(userId);
    }

    @Override
    public List<Long> auditDepartments(long userId, long applicationId) {
        return catalog.auditDepartments(userId, applicationId);
    }

    @Override
    @Transactional
    public void saveAuditDepartments(long userId, long applicationId, Set<Long> departments, String actor) {
        catalog.saveAuditDepartments(userId, applicationId, departments, actor);
    }

    @Override
    @Transactional
    public Map<String, Object> importGrants(GrantImportInput input, AdminPrincipal admin) {
        return catalog.importGrants(input, admin);
    }

    @Override
    @Transactional
    public long requestGlobalRole(GlobalRequestInput input, ApplicationCaller caller) {
        return catalog.requestGlobalRole(input, caller);
    }

    @Override
    @Transactional
    public GlobalGovernanceView openGlobalReview(GlobalReviewInput input, AdminPrincipal admin) {
        return catalog.openGlobalReview(input, admin);
    }

    @Override
    public Map<String, Object> globalGovernanceCases(GovernanceStatus status, int page, int size, AdminPrincipal admin) {
        return catalog.globalGovernanceCases(status, page, size, admin);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GlobalGovernanceView decideGlobalGovernance(long id, GlobalDecisionInput input, AdminPrincipal admin) {
        return catalog.decideGlobalGovernance(id, input, admin);
    }

    @Override
    public List<String> assignedRoleCodes(long userId, long applicationId) {
        return catalog.assignedRoleCodes(userId, applicationId);
    }

    @Override
    public Map<Long, List<String>> assignedRoleCodes(Set<Long> userIds, long applicationId) {
        return catalog.assignedRoleCodes(userIds, applicationId);
    }

    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public EffectivePermissions effectivePermissions(long userId, long applicationId) {
        return catalog.effectivePermissions(userId, applicationId);
    }

    @Override @Transactional
    public List<Grant> replaceGrants(long user, Set<Long> roleIds, AdminPrincipal admin) {
        return catalog.replaceGrants(user, roleIds, admin);
    }
}
