package com.melonhub.rbac.controller;

import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.service.port.constraint.ConstraintUseCase.*;

import static com.melonhub.rbac.security.AdminFunction.AUTHORIZATION_ASSIGN;
import static com.melonhub.rbac.security.AdminFunction.AUTHORIZATION_CONFIGURE;
import static com.melonhub.rbac.security.AdminFunction.AUTHORIZATION_VIEW;
import static com.melonhub.rbac.security.AdminFunction.GOVERNANCE_VIEW;
import static com.melonhub.rbac.security.AdminFunction.REQUEST_APPROVE;
import static com.melonhub.rbac.security.AdminFunction.REVIEW_MANAGE;

import com.melonhub.rbac.dto.ApiCatalogContracts.Decision;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportRow;
import com.melonhub.rbac.dto.ApiCatalogContracts.Operation;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.dto.AuthorizationContracts.AuditScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Grant;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalDecisionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalGovernanceView;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalReviewInput;
import com.melonhub.rbac.service.port.authorization.GovernanceStatus;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Role;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.AdminAccess;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.RequiresFunction;
import com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/authorization")
public class AuthorizationController {
    private final AuthorizationUseCase authorization;
    private final ApiCatalogUseCase catalog;
    private final ConsoleActionCatalog consoleActions;

    public AuthorizationController(AuthorizationUseCase authorization, ApiCatalogUseCase catalog,
                                   ConsoleActionCatalog consoleActions) {
        this.consoleActions = consoleActions;
        this.authorization = authorization;
        this.catalog = catalog;
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/applications/{app}/permissions")
    List<Permission> permissions(@PathVariable @Positive long app, HttpServletRequest request) {
        requireApplicationScope(request, app);
        return authorization.permissions(app);
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PostMapping("/applications/{app}/permissions")
    @ResponseStatus(HttpStatus.CREATED)
    Permission createPermission(@PathVariable @Positive long app, @Valid @RequestBody PermissionInput input, HttpServletRequest request) {
        return authorization.savePermission(app, null, input, requireApplicationConfiguration(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PutMapping("/applications/{app}/permissions/{id}")
    Permission updatePermission(@PathVariable @Positive long app, @PathVariable @Positive long id,
                                @Valid @RequestBody PermissionInput input, HttpServletRequest request) {
        return authorization.savePermission(app, id, input, requireApplicationConfiguration(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @DeleteMapping("/applications/{app}/permissions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deletePermission(@PathVariable @Positive long app, @PathVariable @Positive long id, HttpServletRequest request) {
        authorization.deletePermission(app, id, requireApplicationConfiguration(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/roles")
    List<Role> roles(HttpServletRequest request) {
        requireGlobalScope(request);
        return authorization.roles();
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    Role createRole(@Valid @RequestBody RoleInput input, HttpServletRequest request) {
        AdminPrincipal admin = requireGlobalScope(request);
        return authorization.saveRole(null, input, admin.actor(), admin);
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PutMapping("/roles/{id}")
    Role updateRole(@PathVariable @Positive long id, @Valid @RequestBody RoleInput input, HttpServletRequest request) {
        AdminPrincipal admin = requireGlobalScope(request);
        return authorization.saveRole(id, input, admin.actor(), admin);
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRole(@PathVariable @Positive long id, HttpServletRequest request) {
        authorization.deleteRole(id, requireGlobalScope(request));
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/users/{user}/roles")
    List<Grant> grants(@PathVariable @Positive long user, HttpServletRequest request) {
        requireGlobalScope(request);
        return authorization.grants(user);
    }

    @RequiresFunction(AUTHORIZATION_ASSIGN)
    @PutMapping("/users/{user}/roles/{role}")
    Grant grant(@PathVariable @Positive long user, @PathVariable @Positive long role,
                @Valid @RequestBody GrantInput input, HttpServletRequest request) {
        AdminPrincipal admin = requireGlobalScope(request);
        return authorization.grant(user, role, input, admin.actor(), admin);
    }

    @RequiresFunction(AUTHORIZATION_ASSIGN)
    @DeleteMapping("/users/{user}/roles/{role}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable @Positive long user, @PathVariable @Positive long role, HttpServletRequest request) {
        authorization.revoke(user, role, requireGlobalScope(request));
    }

    @RequiresFunction(value = {AUTHORIZATION_ASSIGN, AdminFunction.AUTHORIZATION_IMPORT}, all = true)
    @PostMapping("/role-grants/import")
    Map<String, Object> importGrants(@Valid @RequestBody GrantImportInput input, HttpServletRequest request) {
        AdminPrincipal admin = requireGlobalScope(request);
        return authorization.importGrants(input, admin);
    }

    @RequiresFunction(GOVERNANCE_VIEW)
    @GetMapping("/governance")
    Map<String, Object> governance(@RequestParam(required = false) GovernanceStatus status,
                                   @RequestParam(defaultValue = "1") @Positive int page,
                                   @RequestParam(defaultValue = "20") @Positive @Max(200) int size,
                                   HttpServletRequest request) {
        return authorization.globalGovernanceCases(status, page, size, AdminAccess.of(request));
    }

    @RequiresFunction(REVIEW_MANAGE)
    @PostMapping("/governance/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    GlobalGovernanceView openReview(@Valid @RequestBody GlobalReviewInput input, HttpServletRequest request) {
        return authorization.openGlobalReview(input, AdminAccess.of(request));
    }

    @RequiresFunction({REQUEST_APPROVE, REVIEW_MANAGE})
    @PostMapping("/governance/{id}/decision")
    GlobalGovernanceView decide(@PathVariable @Positive long id, @Valid @RequestBody GlobalDecisionInput input,
                                HttpServletRequest request) {
        return authorization.decideGlobalGovernance(id, input, AdminAccess.of(request));
    }

    @RequiresFunction(com.melonhub.rbac.security.AdminFunction.ROLE_MANAGE)
    @GetMapping("/console-operators/{user}/scope")
    ConsoleScopeInput consoleOperatorScope(@PathVariable @Positive long user, HttpServletRequest request) {
        requireGlobalScope(request);
        return authorization.consoleScope(user);
    }

    @RequiresFunction(com.melonhub.rbac.security.AdminFunction.ROLE_MANAGE)
    @PutMapping("/console-operators/{user}/scope")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setConsoleOperatorScope(@PathVariable @Positive long user, @Valid @RequestBody ConsoleScopeInput input,
                                 HttpServletRequest request) {
        AdminPrincipal admin = requireGlobalScope(request);
        authorization.saveConsoleScope(user, input, admin.actor());
    }

    @RequiresFunction(AdminFunction.ROLE_MANAGE)
    @GetMapping("/users/{user}/applications/{app}/audit-scope")
    Map<String, List<Long>> auditScope(@PathVariable @Positive long user, @PathVariable @Positive long app,
                                      HttpServletRequest request) {
        requireApplicationScope(request, app);
        return Map.of("departmentIds", authorization.auditDepartments(user, app));
    }

    @RequiresFunction(AdminFunction.ROLE_MANAGE)
    @PutMapping("/users/{user}/applications/{app}/audit-scope")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void saveAuditScope(@PathVariable @Positive long user, @PathVariable @Positive long app,
                        @Valid @RequestBody AuditScopeInput input, HttpServletRequest request) {
        AdminPrincipal admin = requireApplicationScope(request, app);
        authorization.saveAuditDepartments(user, app, input.departmentIds(), admin.actor());
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/users/{user}/applications/{app}/permissions")
    EffectivePermissions effective(@PathVariable @Positive long user, @PathVariable @Positive long app, HttpServletRequest request) {
        requireApplicationScope(request, app);
        return authorization.effectivePermissions(user, app);
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/applications/{app}/api-catalog")
    List<Operation> operations(@PathVariable @Positive long app, HttpServletRequest request) {
        requireApplicationScope(request, app);
        if (authorization.isConsoleApplication(app)) {
            return consoleActions.operations(app, authorization.permissions(app));
        }
        return catalog.operations(app);
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PostMapping("/applications/{app}/api-catalog")
    @ResponseStatus(HttpStatus.CREATED)
    Operation createOperation(@PathVariable @Positive long app, @Valid @RequestBody OperationInput input, HttpServletRequest request) {
        return catalog.save(app, null, input, requireApplicationScope(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PutMapping("/applications/{app}/api-catalog/{id}")
    Operation updateOperation(@PathVariable @Positive long app, @PathVariable @Positive long id,
                              @Valid @RequestBody OperationInput input, HttpServletRequest request) {
        return catalog.save(app, id, input, requireApplicationScope(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PutMapping("/applications/{app}/api-catalog/{id}/permissions")
    Operation updateMapping(@PathVariable @Positive long app, @PathVariable @Positive long id,
                            @Valid @RequestBody PermissionMapping input, HttpServletRequest request) {
        return catalog.mapping(app, id, input.permissionIds(), requireApplicationScope(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @DeleteMapping("/applications/{app}/api-catalog/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteOperation(@PathVariable @Positive long app, @PathVariable @Positive long id, HttpServletRequest request) {
        catalog.delete(app, id, requireApplicationScope(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PostMapping("/applications/{app}/api-catalog/preview")
    List<ImportRow> preview(@PathVariable @Positive long app, @Valid @RequestBody ImportInput input, HttpServletRequest request) {
        requireApplicationScope(request, app);
        return catalog.preview(app, input);
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PostMapping("/applications/{app}/api-catalog/import")
    List<ImportRow> apply(@PathVariable @Positive long app, @Valid @RequestBody ImportInput input, HttpServletRequest request) {
        return catalog.apply(app, input, requireApplicationScope(request, app).actor());
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/users/{user}/applications/{app}/api-decision")
    Decision decision(@PathVariable @Positive long user, @PathVariable @Positive long app,
                      @RequestParam @NotBlank @Size(max = 100) String operation, HttpServletRequest request) {
        requireApplicationScope(request, app);
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.bad("控制台按菜单、按钮和目标范围鉴权，请查看用户授权详情");
        }
        return catalog.decide(user, app, operation);
    }

    private static AdminPrincipal requireApplicationScope(HttpServletRequest request, long app) {
        AdminAccess.allDepartments(request);
        return AdminAccess.application(request, app);
    }

    private AdminPrincipal requireApplicationConfiguration(HttpServletRequest request, long app) {
        AdminPrincipal admin = requireApplicationScope(request, app);
        // 节点移动会隐式更新多个已有角色的有效权限，因此平台树需要完整控制台管理权限。
        if (authorization.isConsoleApplication(app)) {
            throw ApiException.conflict("控制台菜单和按钮由平台维护，请在全局角色中勾选权限");
        }
        return admin;
    }

    private static AdminPrincipal requireGlobalScope(HttpServletRequest request) {
        AdminPrincipal admin = AdminAccess.allDepartments(request);
        if (!admin.allApplications()) throw ApiException.forbidden("全局角色需要管理全部应用");
        return admin;
    }

    @org.springframework.beans.factory.annotation.Autowired private ConstraintUseCase constraints;

    public record RuleInput(@jakarta.validation.constraints.NotNull ConstraintScope scope,
                            @jakarta.validation.constraints.NotNull ConstraintType type,
                            @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Size(max=20) Map<String, Object> params,
                            @jakarta.validation.constraints.NotNull Boolean enabled) {
        ConstraintCommand command() { return new ConstraintCommand(scope, type, params, enabled); }
    }
    public record SwitchInput(@jakarta.validation.constraints.NotNull Boolean enabled) {}

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/constraints")
    List<ConstraintDefinition> constraints(HttpServletRequest request) {
        requireGlobalScope(request);
        return constraints.list();
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PostMapping("/constraints")
    @ResponseStatus(HttpStatus.CREATED)
    ConstraintDefinition createConstraint(@Valid @RequestBody RuleInput input, HttpServletRequest request) {
        return constraints.save(null, input.command(), requireGlobalScope(request).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PutMapping("/constraints/{id}")
    ConstraintDefinition updateConstraint(@PathVariable @Positive long id, @Valid @RequestBody RuleInput input,
                                          HttpServletRequest request) {
        return constraints.save(id, input.command(), requireGlobalScope(request).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @PutMapping("/constraints/{id}/enabled")
    ConstraintDefinition enableConstraint(@PathVariable @Positive long id, @Valid @RequestBody SwitchInput input,
                                          HttpServletRequest request) {
        return constraints.enable(id, input.enabled(), requireGlobalScope(request).actor());
    }

    @RequiresFunction(AUTHORIZATION_CONFIGURE)
    @DeleteMapping("/constraints/{id}")
    void deleteConstraint(@PathVariable @Positive long id, HttpServletRequest request) {
        constraints.delete(id, requireGlobalScope(request).actor());
    }

    @RequiresFunction(AUTHORIZATION_VIEW)
    @GetMapping("/constraints/status")
    ConstraintResult constraintStatus(@RequestParam(required=false) @Positive Long userId,
                                      @RequestParam(required=false) @Positive Long roleId,
                                      @RequestParam(required=false) @Positive Long applicationId, HttpServletRequest request) {
        requireGlobalScope(request);
        return constraints.status(userId, roleId, applicationId);
    }

    public record GrantSet(@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Size(max=500)
                           java.util.Set<@jakarta.validation.constraints.NotNull @Positive Long> roleIds) {}

    @RequiresFunction(AUTHORIZATION_ASSIGN)
    @PutMapping("/users/{user}/roles")
    List<Grant> replaceGrants(@PathVariable @Positive long user, @Valid @RequestBody GrantSet input, HttpServletRequest request) {
        return authorization.replaceGrants(user, input.roleIds(), requireGlobalScope(request));
    }
}
