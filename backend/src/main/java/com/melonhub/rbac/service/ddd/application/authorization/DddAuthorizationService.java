package com.melonhub.rbac.service.ddd.application.authorization;

import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind;
import com.melonhub.rbac.service.ddd.domain.model.ConsoleOperatorScope.Kind;
import com.melonhub.rbac.service.ddd.domain.repository.AuthorizationStore.ActiveGrant;
import com.melonhub.rbac.service.ddd.domain.repository.AuthorizationStore.GovernancePage;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.UserRow;

import com.melonhub.rbac.service.ddd.application.cache.DddReads;
import com.melonhub.rbac.service.port.common.ReadModels.Snapshot;

import com.melonhub.rbac.service.ddd.domain.repository.AuthorizationStore;
import com.melonhub.rbac.service.port.authorization.AuthorizationSubjects;
import com.melonhub.rbac.service.port.identity.IdentityDirectoryStore;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore;
import com.melonhub.rbac.dto.AuthorizationContracts.EffectivePermissions;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.Grant;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportRow;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalDecisionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalGovernanceView;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalRequestInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GlobalReviewInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceDecision;
import com.melonhub.rbac.service.port.authorization.GovernanceKind;
import com.melonhub.rbac.service.port.authorization.GovernanceStatus;
import com.melonhub.rbac.dto.AuthorizationContracts.Permission;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.Role;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.service.ddd.domain.model.ApplicationPermission;
import com.melonhub.rbac.service.ddd.domain.model.ConsoleOperatorScope;
import com.melonhub.rbac.service.ddd.domain.model.GlobalRole;
import com.melonhub.rbac.service.ddd.domain.model.GlobalRoleGrant;
import com.melonhub.rbac.service.ddd.domain.model.GlobalRoleGovernance;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.ApplicationCaller;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.audit.AuditWriter;
import com.melonhub.rbac.service.port.webhook.AuthorizationEventSink;
import com.melonhub.rbac.service.port.constraint.ConstraintContext;
import com.melonhub.rbac.service.port.constraint.ConstraintUseCase;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 全局角色、授予和审批。 */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddAuthorizationService implements AuthorizationUseCase {
    private static final Comparator<Permission> PERMISSION_ORDER = Comparator.comparingInt(Permission::sortOrder)
            .thenComparingLong(Permission::id);

    private final AuthorizationStore dao;
    private final IdentityDirectoryStore directory;
    private final IdentitySessionStore identities;
    private final AuthorizationSubjects subjects;
    private final AuditWriter rbac;
    private final DddReads cache;
    private final AuthorizationEventSink webhooks;
    private final TransactionTemplate authorizationSnapshot;
    @org.springframework.beans.factory.annotation.Autowired private ConstraintUseCase rules;

    public DddAuthorizationService(AuthorizationStore dao, IdentityDirectoryStore directory, IdentitySessionStore identities,
                                AuthorizationSubjects subjects, AuditWriter rbac,
                                DddReads cache, AuthorizationEventSink webhooks,
                                PlatformTransactionManager transactions) {
        this.dao = dao;
        this.directory = directory;
        this.identities = identities;
        this.subjects = subjects;
        this.rbac = rbac;
        this.cache = cache;
        this.webhooks = webhooks;
        this.authorizationSnapshot = new TransactionTemplate(transactions);
        this.authorizationSnapshot.setReadOnly(true);
        this.authorizationSnapshot.setIsolationLevel(TransactionTemplate.ISOLATION_REPEATABLE_READ);
    }

    @Override
    public boolean isConsoleApplication(long applicationId) {
        return dao.applicationId(ConsoleIdentityUseCase.APPLICATION_CODE).filter(id -> id == applicationId).isPresent();
    }

    @Override
    public List<Permission> permissions(long applicationId) {
        return cache.tree(applicationId, () -> {
            requireApplication(applicationId);
            return dao.permissions(applicationId).stream().map(DddAuthorizationService::permission).toList();
        });
    }

    @Override
    @Transactional
    public Permission savePermission(long applicationId, Long id, PermissionInput input, String actor) {
        dao.lockConfiguration();
        if (isConsoleApplication(applicationId)) throw ApiException.conflict("内置菜单和按钮由平台维护，请在全局角色中分配权限");
        requireApplication(applicationId);
        Map<Long, ApplicationPermission> tree = permissionTree(applicationId);
        ApplicationPermission node = id == null ? new ApplicationPermission(applicationId) : requirePermission(tree, id);
        if (id != null && !node.kind().name().equals(input.kind().name())) {
            throw ApiException.conflict("已有权限节点的类型不可变更");
        }
        validateParent(tree, id, input);
        node.configure(input.parentId(), input.code(), input.name(), ApplicationPermission.Kind.valueOf(input.kind().name()),
                input.route(), input.sortOrder(), input.enabled());
        dao.save(node, id == null);
        notifyApplications(Set.of(applicationId), "permission.updated");
        rbac.audit(actor, id == null ? "APPLICATION_PERMISSION_CREATED" : "APPLICATION_PERMISSION_UPDATED", node.code(), null, applicationId);
        return permission(node);
    }

    @Override
    @Transactional
    public void deletePermission(long applicationId, long id, String actor) {
        dao.lockConfiguration();
        if (isConsoleApplication(applicationId)) throw ApiException.conflict("内置菜单和按钮由平台维护，请在全局角色中分配权限");
        ApplicationPermission node = requirePermission(permissionTree(applicationId), id);
        dao.delete(node);
        notifyApplications(Set.of(applicationId), "permission.deleted");
        rbac.audit(actor, "APPLICATION_PERMISSION_DELETED", node.code(), null, applicationId);
    }

    @Override
    public List<Role> roles() {
        return dao.roles().stream().map(DddAuthorizationService::role).toList();
    }

    @Override
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor) {
        return saveRole(id, input, actor, null);
    }

    @Override
    @Transactional
    public Role saveRole(Long id, RoleInput input, String actor, AdminPrincipal admin) {
        dao.lockConfiguration();
        Map<Long, GlobalRole> graph = roleGraph();
        Set<Long> parents = reachableRoles(input.parentIds(), graph, false);
        if (id != null && parents.contains(id)) throw ApiException.conflict("角色继承不能形成循环");
        List<ApplicationPermission> permissions = dao.permissions(input.permissionIds());
        if (permissions.size() != input.permissionIds().size()) throw ApiException.bad("所选权限不存在");
        GlobalRole role = id == null ? new GlobalRole() : requireRole(graph, id);
        if (ConsoleIdentityUseCase.RECOVERY_ROLE.equals(input.code())
                || id != null && ConsoleIdentityUseCase.RECOVERY_ROLE.equals(role.code())) {
            throw ApiException.conflict("平台超级管理员为内置恢复角色，请新建角色配置其他权限");
        }
        Set<Long> changedPermissions = new HashSet<>(permissionIds(parents, graph));
        changedPermissions.addAll(input.permissionIds());
        if (id != null) changedPermissions.addAll(permissionIds(reachableRoles(Set.of(id), graph, false), graph));
        requireConsoleDelegation(admin, changedPermissions);
        for (ApplicationPermission permission : permissions) {
            if (AdminFunction.ACCOUNT_MANAGE.code().equals(permission.code()) && isConsoleApplication(permission.applicationId())
                    && (id == null || !role.permissionIds().contains(permission.id()))) {
                throw ApiException.conflict("旧管理员账号权限已退役，请选择用户管理或平台委派权限");
            }
        }
        validateConstraints(ConstraintScope.ROLE_PERMISSION,
                new ConstraintContext(0L, id == null ? 0L : id, Set.of(), input.permissionIds(),
                        permissions.stream().map(ApplicationPermission::applicationId).findFirst().orElse(0L), "role.permissions"));
        Set<Long> affected = id == null ? new HashSet<>() : applicationIds(Set.of(id), graph);
        affected.addAll(permissions.stream().map(ApplicationPermission::applicationId).toList());
        affected.addAll(applicationIds(parents, graph));
        role.configure(input.code(), input.name(), input.description() == null ? "" : input.description(), input.enabled(),
                input.parentIds(), input.permissionIds());
        dao.save(role, id == null);
        notifyApplications(affected, "role.permissions.changed");
        rbac.audit(actor, id == null ? "GLOBAL_ROLE_CREATED" : "GLOBAL_ROLE_UPDATED", role.code(), null, null);
        return role(role);
    }

    @Override
    @Transactional
    public void deleteRole(long roleId, AdminPrincipal admin) {
        dao.lockConfiguration();
        Map<Long, GlobalRole> graph = roleGraph();
        GlobalRole role = requireRole(graph, roleId);
        if (ConsoleIdentityUseCase.RECOVERY_ROLE.equals(role.code())) throw ApiException.conflict("不能删除平台超级管理员角色");
        Set<Long> affected = applicationIds(Set.of(roleId), graph);
        requireConsoleDelegation(admin, permissionIds(reachableRoles(Set.of(roleId), graph, false), graph));
        dao.delete(role);
        notifyApplications(affected, "role.deleted");
        rbac.audit(admin.actor(), "GLOBAL_ROLE_DELETED", role.code(), null, null);
    }

    @Override
    public List<Grant> grants(long userId) {
        return dao.grants(userId).stream().map(DddAuthorizationService::grant).toList();
    }

    @Override
    @Transactional
    public Grant grant(long userId, long roleId, GrantInput input, String actor) {
        return grant(userId, roleId, input, actor, null);
    }

    @Override
    @Transactional
    public Grant grant(long userId, long roleId, GrantInput input, String actor, AdminPrincipal admin) {
        lockUserAndConfiguration(userId);
        Map<Long, GlobalRole> graph = roleGraph();
        GlobalRole role = requireRole(graph, roleId);
        requireConsoleDelegation(admin, permissionIds(reachableRoles(Set.of(roleId), graph, false), graph));
        return grant(userId, role, input, applicationIds(Set.of(roleId), graph), actor);
    }

    private Grant grant(long userId, GlobalRole role, GrantInput input, Set<Long> applications, String actor) {
        if (!role.enabled()) throw ApiException.conflict("角色已停用");
        if (input.expiresAt() != null && !input.expiresAt().isAfter(Instant.now())) {
            throw ApiException.bad("到期时间应晚于当前时间");
        }
        GlobalRoleGrant grant = dao.grant(userId, role.id()).orElseGet(() -> new GlobalRoleGrant(userId, role.id()));
        boolean created = grant.id() == null;
        Set<Long> currentRoles = new HashSet<>(dao.activeRoleIds(Set.of(userId)).getOrDefault(userId, Set.of()));
        currentRoles.add(role.id());
        validateConstraints(ConstraintScope.USER_ROLE,
                new ConstraintContext(userId, role.id(), currentRoles, Set.of(), 0L, "grant"));
        grant.grant(actor, input.expiresAt());
        dao.save(grant, created);
        notifyUserRolesChanged(userId, Set.of(role.id()), applications);
        rbac.audit(actor, "GLOBAL_ROLE_GRANTED", role.code(), null, null, "用户 ID " + userId);
        return grant(grant);
    }

    @Override
    @Transactional
    public void revoke(long userId, long roleId, AdminPrincipal admin) {
        lockUserAndConfiguration(userId);
        GlobalRoleGrant grant = dao.grant(userId, roleId).orElseThrow(() -> ApiException.missing("角色分配不存在"));
        Map<Long, GlobalRole> graph = roleGraph();
        Set<Long> affected = applicationIds(Set.of(roleId), graph);
        requireConsoleDelegation(admin, permissionIds(reachableRoles(Set.of(roleId), graph, false), graph));
        revoke(userId, grant, requireRole(graph, roleId), affected, admin.actor());
    }

    private void revoke(long userId, GlobalRoleGrant grant, GlobalRole role, Set<Long> applications, String actor) {
        Set<Long> currentRoles = new HashSet<>(dao.activeRoleIds(Set.of(userId)).getOrDefault(userId, Set.of()));
        currentRoles.remove(role.id());
        validateConstraints(ConstraintScope.USER_ROLE,
                new ConstraintContext(userId, role.id(), currentRoles, Set.of(), 0L, "revoke"));
        dao.delete(grant);
        notifyUserRolesChanged(userId, Set.of(role.id()), applications);
        rbac.audit(actor, "GLOBAL_ROLE_REVOKED", role.code(), null, null, "用户 ID " + userId);
    }

    private void validateConstraints(ConstraintScope scope, ConstraintContext context) {
        rules.validate(scope, context);
    }

    @Override
    @Transactional
        public void saveConsoleScope(long userId, ConsoleScopeInput input, String actor) {
        lockUserAndConfiguration(userId);
        Kind kind = ConsoleOperatorScope.Kind.valueOf(input.kind().name());
        if (input.departmentIds() != null) {
            Set<Long> ids = input.departmentIds();
            if (kind != ConsoleOperatorScope.Kind.DEPARTMENT || input.targetId() != null || ids.isEmpty()) {
                throw ApiException.bad("多部门管理范围只可指定部门列表");
            }
            if (!directory.departmentsExist(ids)) throw ApiException.missing("部门不存在");
            if (ids.size() == 1) dao.saveConsoleScope(userId, kind, ids.iterator().next(), null);
            else dao.saveConsoleDepartments(userId, ids);
            rbac.audit(actor, "UNIFIED_CONSOLE_SCOPE_CHANGED", "用户 ID " + userId, null, null,
                    "DEPARTMENT " + ids.stream().sorted().toList());
            return;
        }
        Long department = kind == ConsoleOperatorScope.Kind.DEPARTMENT ? input.targetId() : null;
        Long application = kind == ConsoleOperatorScope.Kind.APPLICATION ? input.targetId() : null;
        if ((kind == ConsoleOperatorScope.Kind.PLATFORM) != (input.targetId() == null)) {
            throw ApiException.bad("范围类型与目标不匹配");
        }
        if (department != null && !directory.departmentExists(department)) throw ApiException.missing("部门不存在");
        if (application != null) requireApplication(application);
        dao.saveConsoleScope(userId, kind, department, application);
        rbac.audit(actor, "UNIFIED_CONSOLE_SCOPE_CHANGED", "用户 ID " + userId, department, application, kind.name());
    }

    @Override
    public ConsoleScopeInput consoleScope(long userId) {
        return dao.consoleScope(userId).map(scope -> {
            ConsoleScopeKind kind = com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind.valueOf(scope.kind().name());
            if (scope.departmentIds().size() > 1) return new ConsoleScopeInput(kind, null, scope.departmentIds());
            return new ConsoleScopeInput(kind, scope.kind() == ConsoleOperatorScope.Kind.DEPARTMENT
                    ? scope.departmentId() : scope.applicationId());
        }).orElse(null);
    }

    @Override
    public List<Long> auditDepartments(long userId, long applicationId) {
        requireApplication(applicationId);
        return dao.auditDepartments(userId, applicationId);
    }

    @Override
    @Transactional
    public void saveAuditDepartments(long userId, long applicationId, Set<Long> departments, String actor) {
        if (subjects.lockUsers(Set.of(userId)).isEmpty()) throw ApiException.missing("用户不存在");
        requireApplication(applicationId);
        if (!directory.departmentsExist(departments)) throw ApiException.missing("存在未登记的部门");
        dao.saveAuditDepartments(userId, applicationId, departments);
        rbac.audit(actor, "APPLICATION_AUDIT_SCOPE_CHANGED", "用户 ID " + userId, null, applicationId,
                "部门 ID " + departments.stream().sorted().toList());
    }

    @Override
    @Transactional
    public Map<String, Object> importGrants(GrantImportInput input, AdminPrincipal admin) {
        String actor = admin.actor();
        List<String> externalIds = input.grants().stream().map(GrantImportRow::externalId).toList();
        if (input.grants().stream().map(row -> List.of(row.externalId(), row.roleCode())).distinct().count() != externalIds.size())
            throw ApiException.bad("同一批次不能重复导入用户角色关系");
        externalIds = externalIds.stream().distinct().toList();
        List<UserRow> users = directory.lockEnabledUsersByExternalIds(externalIds);
        if (users.size() != externalIds.size()) throw ApiException.conflict("至少一个用户不存在或已停用");
        dao.lockConfiguration();
        Map<String, GlobalRole> roles = dao.roles().stream().collect(Collectors.toMap(GlobalRole::code, Function.identity()));
        Map<Long, GlobalRole> graph = dao.roles().stream().collect(Collectors.toMap(GlobalRole::id, Function.identity()));
        Set<Long> affectedRoles = new HashSet<>();
        for (GrantImportRow row : input.grants()) {
            GlobalRole role = roles.get(row.roleCode());
            if (role == null || !role.enabled()) throw ApiException.conflict("导入角色不存在或已停用: " + row.roleCode());
            if (row.expiresAt() != null && !row.expiresAt().isAfter(Instant.now())) throw ApiException.bad("到期时间应晚于当前时间");
            affectedRoles.add(role.id());
        }
        requireConsoleDelegation(admin, permissionIds(reachableRoles(affectedRoles, graph, false), graph));
        Map<String, Long> userIds = users.stream().collect(Collectors.toMap(IdentitySessionStore.UserRow::externalId, IdentitySessionStore.UserRow::id));
        Map<Long, Set<Long>> proposed = new HashMap<>();
        Map<Long, Set<Long>> current = dao.activeRoleIds(new HashSet<>(userIds.values()));
        for (GrantImportRow row : input.grants()) {
            long uid = userIds.get(row.externalId());
            proposed.computeIfAbsent(uid, key -> new HashSet<>(current.getOrDefault(key, Set.of())))
                    .add(roles.get(row.roleCode()).id());
        }
        proposed.forEach((uid, ids) -> validateConstraints(ConstraintScope.USER_ROLE,
                new ConstraintContext(uid, 0L, ids, Set.of(), 0L, "import")));
        ArrayList<GlobalRoleGrant> newGrants = new ArrayList<GlobalRoleGrant>();
        HashMap<Long, Set<Long>> changedByUser = new HashMap<Long, Set<Long>>();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        for (GrantImportRow row : input.grants()) {
            long userId = userIds.get(row.externalId());
            GlobalRole role = roles.get(row.roleCode());
            GlobalRoleGrant grant = dao.grant(userId, role.id()).orElseGet(() -> new GlobalRoleGrant(userId, role.id()));
            boolean isNew = grant.id() == null;
            if (!isNew && Objects.equals(grant.expiresAt(), row.expiresAt())) {
                unchanged++;
                continue;
            }
            grant.grant(actor, row.expiresAt());
            if (isNew) {
                newGrants.add(grant);
                created++;
            } else {
                dao.save(grant, false);
                updated++;
            }
            changedByUser.computeIfAbsent(userId, ignored -> new LinkedHashSet<>()).add(role.id());
        }
        dao.saveNewBatch(newGrants);
        for (java.util.Map.Entry<Long, Set<Long>> entry : changedByUser.entrySet()) {
            notifyUserRolesChanged(entry.getKey(), entry.getValue(), applicationIds(entry.getValue(), graph));
        }
        if (!changedByUser.isEmpty()) rbac.audit(actor, "GLOBAL_ROLE_GRANTS_IMPORTED", "global role grants", null, null,
                "新建 " + created + "，更新 " + updated + "，未变更 " + unchanged);
        return Map.of("created", created, "updated", updated, "unchanged", unchanged, "total", input.grants().size());
    }

    @Override
    @Transactional
    public long requestGlobalRole(GlobalRequestInput input, ApplicationCaller caller) {
        if (caller.applicationId() <= 0) throw ApiException.unauthorized();
        long userId = directory.lockEnabledUsersByExternalIds(List.of(input.externalId())).stream()
                .findFirst().orElseThrow(() -> ApiException.missing("用户不存在或已停用")).id();
        dao.lockConfiguration();
        Map<Long, GlobalRole> graph = roleGraph();
        GlobalRole role = requireRole(graph, input.roleId());
        Set<Long> applications = applicationIds(Set.of(role.id()), graph);
        if (!role.enabled() || !applications.contains(caller.applicationId())) {
            throw ApiException.missing("该应用没有这个可申请的全局角色");
        }
        GlobalRoleGovernance entry = new GlobalRoleGovernance(GovernanceKind.REQUEST, userId, role, applications,
                caller.applicationId(), input.reason().strip(), input.durationDays(), null, caller.actor());
        dao.save(entry, true);
        rbac.audit(caller.actor(), "GLOBAL_ACCESS_REQUESTED", role.code(), null, caller.applicationId(), "申请 ID " + entry.id());
        return entry.id();
    }

    @Override
    @Transactional
    public GlobalGovernanceView openGlobalReview(GlobalReviewInput input, AdminPrincipal admin) {
        lockUserAndConfiguration(input.userId());
        Map<Long, GlobalRole> graph = roleGraph();
        GlobalRole role = requireRole(graph, input.roleId());
        Set<Long> applications = applicationIds(Set.of(role.id()), graph);
        requireGovernanceScope(admin, AdminFunction.REVIEW_MANAGE, applications);
        GlobalRoleGrant grant = dao.grant(input.userId(), input.roleId()).orElseThrow(() -> ApiException.missing("角色分配不存在"));
        GlobalRoleGovernance entry = new GlobalRoleGovernance(GovernanceKind.REVIEW, input.userId(), role, applications,
                null, input.reason().strip(), null, grant, admin.actor());
        dao.save(entry, true);
        rbac.audit(admin.actor(), "GLOBAL_REVIEW_OPENED", role.code(), null, null, "复核 ID " + entry.id());
        return governanceView(entry);
    }

    @Override
    public Map<String, Object> globalGovernanceCases(GovernanceStatus status, int page, int size, AdminPrincipal admin) {
        requireGovernanceScope(admin, AdminFunction.GOVERNANCE_VIEW, Set.of());
        GovernancePage result = dao.governanceCases(status, admin.allApplications() ? null : admin.applicationIds(), page, size);
        return Map.of("items", result.items().stream().map(DddAuthorizationService::governanceView).toList(),
                "total", result.total(), "page", page, "size", size);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GlobalGovernanceView decideGlobalGovernance(long id, GlobalDecisionInput input, AdminPrincipal admin) {
        GlobalRoleGovernance original = dao.governanceCase(id, false).orElseThrow(() -> ApiException.missing("申请或复核不存在"));
        long userId = original.userId();
        boolean userExists = !subjects.lockUsers(Set.of(userId)).isEmpty();
        dao.lockConfiguration();
        GlobalRoleGovernance entry = governanceCase(id);
        boolean request = entry.kind() == GovernanceKind.REQUEST;
        boolean approvalDecision = input.decision() == GovernanceDecision.APPROVE || input.decision() == GovernanceDecision.REJECT;
        if (request != approvalDecision) throw ApiException.bad("决定与申请或复核类型不匹配");
        AdminFunction function = request ? AdminFunction.REQUEST_APPROVE : AdminFunction.REVIEW_MANAGE;
        requireGovernanceScope(admin, function, entry.applicationIds());
        if (entry.status() != (request ? GovernanceStatus.PENDING : GovernanceStatus.OPEN)) {
            throw ApiException.conflict("申请或复核已经处理");
        }
        if (!entry.applicationIds().equals(input.applicationIds())) throw ApiException.conflict("请确认完整的应用影响范围");
        Map<Long, GlobalRole> graph = roleGraph();
        GlobalRole role = graph.get(entry.roleId());
        Set<Long> currentApps = role == null ? Set.of() : applicationIds(Set.of(role.id()), graph);
        requireGovernanceScope(admin, function, currentApps);
        if ((input.decision() == GovernanceDecision.APPROVE || input.decision() == GovernanceDecision.REVOKE)
                && role != null && !currentApps.equals(entry.applicationIds())) {
            throw ApiException.conflict("角色涉及的应用已变化，请结束本次处理并重新提交");
        }
        if (role != null && (input.decision() == GovernanceDecision.APPROVE || input.decision() == GovernanceDecision.REVOKE)) {
            requireConsoleDelegation(admin, permissionIds(reachableRoles(Set.of(role.id()), graph, false), graph));
        }

        GovernanceStatus outcome;
        switch (input.decision()) {
            case APPROVE -> {
                if (!userExists || identities.userById(userId).isEmpty() || role == null) {
                    throw ApiException.conflict("用户或角色已不可用");
                }
                if (dao.grant(userId, role.id()).filter(grant -> active(grant, Instant.now())).isPresent()) {
                    throw ApiException.conflict("用户已获得该角色");
                }
                Instant expiresAt = entry.durationDays() == null ? null : Instant.now().plus(entry.durationDays(), ChronoUnit.DAYS);
                Grant grant = grant(userId, role, new GrantInput(expiresAt), currentApps, admin.actor());
                entry.recordApproval(grant.grantId(), grant.expiresAt());
                outcome = GovernanceStatus.APPROVED;
            }
            case REJECT -> outcome = GovernanceStatus.REJECTED;
            case KEEP -> outcome = GovernanceStatus.KEPT;
            case REVOKE -> {
                GlobalRoleGrant grant = role == null ? null : dao.grant(userId, role.id()).orElse(null);
                if (grant == null || !grant.grantId().equals(entry.grantId()) || !active(grant, Instant.now())) {
                    outcome = GovernanceStatus.SKIPPED;
                } else {
                    revoke(userId, grant, role, currentApps, admin.actor());
                    outcome = GovernanceStatus.REVOKED;
                }
            }
            default -> throw ApiException.bad("不支持的决定");
        }
        entry.close(outcome, admin.actor(), input.comment());
        dao.save(entry, false);
        rbac.audit(admin.actor(), "GLOBAL_GOVERNANCE_" + outcome.name(), entry.roleCode(), null,
                entry.sourceApplicationId(), "记录 ID " + entry.id());
        return governanceView(entry);
    }

    private GlobalRoleGovernance governanceCase(long id) {
        return dao.governanceCase(id, true).orElseThrow(() -> ApiException.missing("申请或复核不存在"));
    }

    private static boolean active(GlobalRoleGrant grant, Instant now) {
        return grant.expiresAt() == null || grant.expiresAt().isAfter(now);
    }

    private static void requireGovernanceScope(AdminPrincipal admin, AdminFunction function, Set<Long> applications) {
        if (!admin.canUse(function) || !admin.allDepartments()
                || (!admin.allApplications() && !admin.applicationIds().containsAll(applications))) {
            throw ApiException.forbidden("需要全部部门及角色涉及的全部应用的管理权限");
        }
    }

    /** 控制台角色只能由有角色管理权限的操作人处理，且权限上限包括节点祖先。 */
    private void requireConsoleDelegation(AdminPrincipal admin, Set<Long> ids) {
        if (admin == null || ids.isEmpty()) return;
        Long console = dao.applicationId(ConsoleIdentityUseCase.APPLICATION_CODE).orElse(null);
        if (console == null) return;
        List<Long> consoleIds = dao.permissions(ids).stream().filter(permission -> permission.applicationId() == console)
                .map(ApplicationPermission::id).toList();
        if (consoleIds.isEmpty()) return;
        if (!admin.canUse(AdminFunction.ROLE_MANAGE) || !admin.canAccessApplication(console)) {
            throw ApiException.forbidden("该角色包含平台管理权限");
        }
        Map<Long, ApplicationPermission> tree = permissionTree(console);
        for (long id : consoleIds) {
            ApplicationPermission node = tree.get(id);
            while (node != null) {
                AdminFunction function = AdminFunction.of(node.code());
                if (function != null && function.unified() && !admin.canUse(function)) throw ApiException.forbidden("不能授予自己没有的平台权限");
                node = tree.get(node.parentId());
            }
        }
    }

    private static GlobalGovernanceView governanceView(GlobalRoleGovernance entry) {
        return new GlobalGovernanceView(entry.id(), entry.kind(), entry.status(), entry.userId(), entry.roleId(),
                entry.roleCode(), entry.applicationIds(), entry.reason(), entry.durationDays(), entry.grantId(),
                entry.expiresAt(), entry.openedBy(), entry.openedAt(), entry.decidedBy(), entry.decidedAt(), entry.decisionComment());
    }

    @Override
    public List<String> assignedRoleCodes(long userId, long applicationId) {
        return assignedRoleCodes(Set.of(userId), applicationId).getOrDefault(userId, List.of());
    }

    @Override
    public Map<Long, List<String>> assignedRoleCodes(Set<Long> userIds, long applicationId) {
        if (userIds.isEmpty() || !dao.applicationEnabled(applicationId)) return Map.of();
        Map<Long, Set<Long>> active = dao.activeRoleIds(userIds);
        if (active.isEmpty()) return Map.of();
        Map<Long, GlobalRole> graph = roleGraph();
        Set<Long> applicationPermissions = dao.permissions(applicationId).stream()
                .map(ApplicationPermission::id).collect(Collectors.toSet());
        return active.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                row -> reachableRoles(row.getValue(), graph, true).stream()
                        .map(graph::get)
                        .filter(role -> role.permissionIds().stream().anyMatch(applicationPermissions::contains))
                        .map(GlobalRole::code).sorted().toList()));
    }

    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public EffectivePermissions effectivePermissions(long userId, long applicationId) {
        // 继承调用方快照时不能把旧快照写到当前 Redis 代，也不能混用其他事务的读取结果。
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return computePermissions(userId, applicationId).permissions();
        }
        return cache.user(userId, applicationId, () ->
                authorizationSnapshot.execute(status -> computePermissions(userId, applicationId))).permissions();
    }

    private Snapshot computePermissions(long userId, long applicationId) {
        EffectivePermissions denied = new EffectivePermissions(userId, applicationId, false, List.of(), List.of());
        if (!cache.enabled(applicationId, () -> dao.applicationEnabled(applicationId))) return new Snapshot(denied, null);
        List<ActiveGrant> active = dao.activeGrants(userId, Instant.now());
        if (active.isEmpty()) return new Snapshot(denied, null);
        Map<Long, GlobalRole> graph = roleGraph();
        Set<Long> roleIds = reachableRoles(active.stream().map(AuthorizationStore.ActiveGrant::roleId).toList(), graph, true);
        Map<Long, ApplicationPermission> tree = permissionTree(applicationId);
        Set<Long> direct = new LinkedHashSet<>();
        Set<Long> inherited = new LinkedHashSet<>();
        Set<Long> effective = new LinkedHashSet<>();
        for (Long roleId : roleIds) {
            effective.addAll(cache.role(roleId, applicationId, () -> graph.get(roleId).permissionIds().stream()
                    .filter(tree::containsKey).collect(Collectors.toSet())));
        }
        for (long granted : effective) {
            List<Long> path = enabledPath(tree, granted);
            if (path.isEmpty()) continue;
            direct.add(granted);
            inherited.addAll(path);
        }
        inherited.removeAll(direct);
        boolean login = direct.stream().anyMatch(id -> tree.get(id).kind() == ApplicationPermission.Kind.LOGIN)
                || inherited.stream().anyMatch(id -> tree.get(id).kind() == ApplicationPermission.Kind.LOGIN);
        Instant expiry = active.stream().map(AuthorizationStore.ActiveGrant::expiresAt).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(null);
        return new Snapshot(new EffectivePermissions(userId, applicationId, login,
                orderedPermissions(tree, direct), orderedPermissions(tree, inherited)), expiry);
    }

    private void requireApplication(long id) {
        if (!subjects.applicationExists(id)) throw ApiException.missing("应用不存在");
    }

    private void lockUserAndConfiguration(long userId) {
        if (subjects.lockUsers(Set.of(userId)).isEmpty()) throw ApiException.missing("用户不存在");
        dao.lockConfiguration();
    }

    private void notifyApplications(Set<Long> applications, String event) {
        for (long id : applications.stream().sorted().toList()) {
            cache.touchApplication(id);
            webhooks.emit(id, event, Map.of("applicationId", id));
        }
    }

    private void notifyUserRolesChanged(long userId, Set<Long> roles, Set<Long> applications) {
        cache.touchUser(userId);
        if (applications.isEmpty()) return;
        Map<String, Object> user = subjects.user(userId).orElseThrow(() -> ApiException.missing("用户不存在"));
        List<Long> roleIds = roles.stream().sorted().toList();
        for (long applicationId : applications.stream().sorted().toList()) {
            webhooks.emit(applicationId, "user.roles.changed", Map.of("applicationId", applicationId,
                    "userId", userId, "externalId", user.get("externalId"), "roleIds", roleIds));
        }
    }

    private Map<Long, ApplicationPermission> permissionTree(long applicationId) {
        return dao.permissions(applicationId).stream().collect(Collectors.toMap(ApplicationPermission::id, Function.identity()));
    }

    private Map<Long, GlobalRole> roleGraph() {
        return dao.roles().stream().collect(Collectors.toMap(GlobalRole::id, Function.identity()));
    }

    private static GlobalRole requireRole(Map<Long, GlobalRole> roles, long id) {
        GlobalRole role = roles.get(id);
        if (role == null) throw ApiException.missing("全局角色不存在");
        return role;
    }

    private static ApplicationPermission requirePermission(Map<Long, ApplicationPermission> tree, long id) {
        ApplicationPermission node = tree.get(id);
        if (node == null) throw ApiException.missing("该应用下没有此权限节点");
        return node;
    }

    private static void validateParent(Map<Long, ApplicationPermission> tree, Long id, PermissionInput input) {
        if (input.kind() == PermissionKind.LOGIN) {
            if (input.parentId() != null) throw ApiException.bad("登录权限必须位于根节点");
            if (tree.values().stream().anyMatch(node -> node.kind() == ApplicationPermission.Kind.LOGIN && !node.id().equals(id))) {
                throw ApiException.conflict("该应用已有登录权限");
            }
            return;
        }
        if (input.parentId() == null) throw ApiException.bad("请选择同一应用的上级权限");
        ApplicationPermission parent = tree.get(input.parentId());
        if (parent == null) throw ApiException.bad("请选择同一应用的上级权限");
        if (parent.kind() == ApplicationPermission.Kind.BUTTON
                || (input.kind() == PermissionKind.BUTTON && parent.kind() == ApplicationPermission.Kind.LOGIN)) {
            throw ApiException.bad("上级权限的类型不适用");
        }
        for (ApplicationPermission ancestor = parent; ancestor != null; ancestor = tree.get(ancestor.parentId())) {
            if (ancestor.id().equals(id)) throw ApiException.conflict("权限树不能形成循环");
        }
    }

    private static Set<Long> reachableRoles(Collection<Long> roots, Map<Long, GlobalRole> roles, boolean onlyEnabled) {
        LinkedHashSet<Long> result = new LinkedHashSet<Long>();
        ArrayDeque<Long> queue = new ArrayDeque<>(roots);
        while (!queue.isEmpty()) {
            long id = queue.removeFirst();
            GlobalRole role = requireRole(roles, id);
            if ((!onlyEnabled || role.enabled()) && result.add(id)) queue.addAll(role.parentIds());
        }
        return result;
    }

    private static Set<Long> permissionIds(Set<Long> roleIds, Map<Long, GlobalRole> roles) {
        return roleIds.stream().flatMap(id -> roles.get(id).permissionIds().stream()).collect(Collectors.toSet());
    }

    private Set<Long> applicationIds(Set<Long> roots, Map<Long, GlobalRole> graph) {
        Set<Long> permissions = permissionIds(reachableRoles(roots, graph, false), graph);
        return dao.permissions(permissions).stream().map(ApplicationPermission::applicationId).collect(Collectors.toCollection(HashSet::new));
    }

    private static List<Long> enabledPath(Map<Long, ApplicationPermission> tree, long leaf) {
        ArrayList<Long> path = new ArrayList<Long>();
        HashSet<Long> visited = new HashSet<Long>();
        for (ApplicationPermission node = tree.get(leaf); node != null; node = tree.get(node.parentId())) {
            if (!node.enabled() || !visited.add(node.id())) return List.of();
            path.add(node.id());
            if (node.kind() == ApplicationPermission.Kind.LOGIN) return path;
        }
        return List.of();
    }

    private static List<Permission> orderedPermissions(Map<Long, ApplicationPermission> tree, Set<Long> ids) {
        return ids.stream().map(tree::get).map(DddAuthorizationService::permission).sorted(PERMISSION_ORDER).toList();
    }

    private static Permission permission(ApplicationPermission node) {
        return new Permission(node.id(), node.applicationId(), node.parentId(), node.code(), node.name(),
                PermissionKind.valueOf(node.kind().name()), node.route(), node.sortOrder(), node.enabled());
    }

    private static Role role(GlobalRole role) {
        return new Role(role.id(), role.code(), role.name(), role.description(), role.enabled(), role.parentIds(), role.permissionIds());
    }

    private static Grant grant(GlobalRoleGrant grant) {
        return new Grant(grant.roleId(), grant.grantId(), grant.grantedBy(), grant.expiresAt());
    }

    @Override @Transactional
    public List<Grant> replaceGrants(long user, Set<Long> roleIds, AdminPrincipal admin) {
        lockUserAndConfiguration(user);
        Map<Long, GlobalRole> graph = roleGraph();
        Map<Long, GlobalRoleGrant> current = dao.grants(user).stream().collect(Collectors.toMap(GlobalRoleGrant::roleId, Function.identity()));
        Set<Long> changed = new HashSet<>(current.keySet());
        changed.addAll(roleIds);
        for (long id : roleIds) {
            if (!requireRole(graph, id).enabled()) throw ApiException.conflict("角色已停用");
        }
        requireConsoleDelegation(admin, permissionIds(reachableRoles(changed, graph, false), graph));
        validateConstraints(ConstraintScope.USER_ROLE, new ConstraintContext(user, 0, roleIds, Set.of(), 0, "replace"));
        for (GlobalRoleGrant grant : current.values()) {
            if (!roleIds.contains(grant.roleId())) dao.delete(grant);
        }
        for (long id : roleIds) {
            GlobalRoleGrant grant = current.get(id);
            if (grant != null && active(grant, Instant.now())) continue;
            if (grant == null) grant = new GlobalRoleGrant(user, id);
            grant.grant(admin.actor(), null);
            dao.save(grant, grant.id() == null);
        }
        notifyUserRolesChanged(user, changed, applicationIds(changed, graph));
        rbac.audit(admin.actor(), "GLOBAL_ROLES_REPLACED", "用户 ID " + user, null, null);
        return grants(user);
    }
}
