package com.melonhub.rbac.service.port.authorization;

import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Grant;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalDecisionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalGovernanceView;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalRequestInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalReviewInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceStatus;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Role;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.ApplicationCaller;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface AuthorizationUseCase {
    boolean isConsoleApplication(long applicationId);
    List<Permission> permissions(long applicationId);
    Permission savePermission(long applicationId, Long permissionId, PermissionInput input, String actor);
    void deletePermission(long applicationId, long permissionId, String actor);
    List<Role> roles();
    Role saveRole(Long roleId, RoleInput input, String actor);
    Role saveRole(Long roleId, RoleInput input, String actor, AdminPrincipal admin);
    void deleteRole(long roleId, AdminPrincipal admin);
    List<Grant> grants(long userId);
    Grant grant(long userId, long roleId, GrantInput input, String actor);
    Grant grant(long userId, long roleId, GrantInput input, String actor, AdminPrincipal admin);
    void revoke(long userId, long roleId, AdminPrincipal admin);
    void saveConsoleScope(long userId, ConsoleScopeInput input, String actor);
    ConsoleScopeInput consoleScope(long userId);
    List<Long> auditDepartments(long userId, long applicationId);
    void saveAuditDepartments(long userId, long applicationId, Set<Long> departments, String actor);
    java.util.Map<String, Object> importGrants(GrantImportInput input, AdminPrincipal admin);
    long requestGlobalRole(GlobalRequestInput input, ApplicationCaller caller);
    GlobalGovernanceView openGlobalReview(GlobalReviewInput input, AdminPrincipal admin);
    java.util.Map<String, Object> globalGovernanceCases(GovernanceStatus status, int page, int size, AdminPrincipal admin);
    GlobalGovernanceView decideGlobalGovernance(long id, GlobalDecisionInput input, AdminPrincipal admin);
    List<String> assignedRoleCodes(long userId, long applicationId);
    Map<Long, List<String>> assignedRoleCodes(Set<Long> userIds, long applicationId);
    EffectivePermissions effectivePermissions(long userId, long applicationId);

    /** grant 的类型化入口，旧客户端沿用原签名。 */
    record AuthorizationCommand(long userId, long roleId, GrantInput input, String actor) {}
    record AuthorizationResult(Grant value) {}

    default AuthorizationResult execute(AuthorizationCommand command) {
        return new AuthorizationResult(grant(command.userId(), command.roleId(), command.input(), command.actor()));
    }

    /** 按一次提交的最终集合校验，保留仍然存在的授权期限。 */
    List<Grant> replaceGrants(long user, Set<Long> roleIds, AdminPrincipal admin);
}
