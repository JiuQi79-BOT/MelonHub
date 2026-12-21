package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.value.DomainException;
import com.melonhub.rbac.service.fullpower.domain.value.GrantDuration;
import com.melonhub.rbac.service.fullpower.domain.value.IsolationDomain;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * 隔离域授权聚合根（部门 × 软件）：封装角色-权限同域约束、用户角色替换与批量追加规划、
 * 角色成员集合差异与并发新成员检测、跨部门配置复制规划，以及强类型的有效角色/权限诊断与自查引擎。
 */
public final class DomainAuthorizationAggregate {
    public record PermissionSpec(long id, String name, String code, String resource, String action) {}

    public record RoleSpec(long id, String name, String code, String description, boolean enabled) {}

    public record AssignedDomainRole(long id, String name, String code, boolean enabled, Instant expiresAt, Object expiresAtView) {
        public boolean isExpiredAt(Instant now) {
            return expiresAt != null && expiresAt.isBefore(now);
        }

        public boolean isEffectiveAt(Instant now) {
            return enabled && !isExpiredAt(now);
        }
    }

    public record PermissionGrant(long permissionId, String code, String name, String resource, String action, long roleId) {}

    public record GrantChange(long roleId, Instant expiresAt, boolean existingRoleExpiryChanged) {}

    public record RoleReplacementPlan(
            List<Long> removedRoleIds,
            List<GrantChange> grantsToApply,
            int expiryChanges,
            Set<Long> finalRoleIds
    ) {}

    public record BatchAdditionPlan(
            Map<Long, List<Long>> rolesToAddByUser,
            Instant sharedExpiry,
            int changedUsers,
            int grantsAdded
    ) {}

    public record MemberSyncPlan(
            Set<Long> lateMembers,
            List<Long> added,
            List<Long> removed
    ) {
        public boolean requiresRetry() { return !lateMembers.isEmpty(); }
    }

    public record DomainCopyPlan(
            List<PermissionSpec> permissionsToCreate,
            Map<Long, Long> existingPermissionMap,
            List<RoleCopyItem> rolesToCreate,
            int permissionsSkipped,
            int rolesSkipped
    ) {}

    public record RoleCopyItem(RoleSpec sourceRole, List<Long> sourcePermissionIds) {}

    public record DomainRoleAssessment(
            List<String> issues,
            List<String> notices,
            Set<Long> usableRoleIds,
            Set<Long> activeRoleIds,
            List<Map<String, Object>> roleViews
    ) {}

    public record SelfAccessPreparation(
            List<Long> usableRoleIds,
            List<Map<String, Object>> roleViews
    ) {}

    private final IsolationDomain domain;

    public DomainAuthorizationAggregate(IsolationDomain domain) {
        this.domain = domain;
    }

    public IsolationDomain domain() { return domain; }

    public static String formatRemaining(Object... countUnitPairs) {
        ArrayList<String> parts = new ArrayList<String>();
        for (int i = 0; i < countUnitPairs.length; i += 2) {
            long n = (Long) countUnitPairs[i];
            if (n > 0) parts.add(n + " " + countUnitPairs[i + 1]);
        }
        return String.join("、", parts);
    }

    public static void assertDepartmentDeletable(long[] usage) {
        String left = formatRemaining(usage[0], "名成员", usage[1], "个角色", usage[2], "个权限", usage[3], "名限定于该部门的管理员");
        if (!left.isEmpty()) {
            throw DomainException.conflict("部门下还有 " + left + "，请先移除后再删除");
        }
    }

    public static void assertApplicationDeletable(long[] usage) {
        String left = formatRemaining(usage[0], "个角色", usage[1], "个权限");
        if (!left.isEmpty()) {
            throw DomainException.conflict("软件下还有 " + left + "，请先删除，或改为停用");
        }
    }

    public RoleReplacementPlan planUserRoleReplacement(
            Collection<Long> requestedRoles,
            Map<Long, Instant> currentExpiries,
            Integer expiresInDays,
            List<GrantDuration.RoleExpiryOverride> overrides,
            Instant now
    ) {
        Instant base = now.truncatedTo(ChronoUnit.SECONDS);
        LinkedHashSet<Long> wanted = new LinkedHashSet<>(requestedRoles);
        Map<Long, Instant> explicit = GrantDuration.resolveExplicitMap(wanted, overrides, base);
        Instant uniform = GrantDuration.fromDays(expiresInDays, base);
        List<Long> removed = currentExpiries.keySet().stream().filter(role -> !wanted.contains(role)).toList();
        ArrayList<GrantChange> grants = new ArrayList<GrantChange>();
        int expiryChanges = 0;
        for (long role : wanted) {
            boolean held = currentExpiries.containsKey(role);
            Instant target;
            if (explicit.containsKey(role)) target = explicit.get(role);
            else if (uniform != null) target = uniform;
            else if (held) continue;
            else target = null;
            Instant was = currentExpiries.get(role);
            if (held && Objects.equals(was, target)) continue;
            grants.add(new GrantChange(role, target, held));
            if (held) expiryChanges++;
        }
        return new RoleReplacementPlan(removed, grants, expiryChanges, wanted);
    }

    public BatchAdditionPlan planBatchRoleAdditions(
            Collection<Long> orderedUsers,
            Collection<Long> orderedRoles,
            Map<Long, Map<Long, Instant>> currentAssignmentsByUser,
            Integer expiresInDays,
            Instant fixedNow
    ) {
        Instant base = fixedNow.truncatedTo(ChronoUnit.SECONDS);
        Instant expires = GrantDuration.fromDays(expiresInDays, base);
        LinkedHashMap<Long, List<Long>> toAddByUser = new LinkedHashMap<Long, List<Long>>();
        int changedUsers = 0, grantsAdded = 0;
        for (long userId : orderedUsers) {
            Map<Long, Instant> current = currentAssignmentsByUser.getOrDefault(userId, Map.of());
            ArrayList<Long> added = new ArrayList<Long>();
            for (long roleId : orderedRoles) {
                Instant held = current.get(roleId);
                if (current.containsKey(roleId) && (held == null || held.isAfter(base))) continue;
                added.add(roleId);
            }
            if (!added.isEmpty()) {
                toAddByUser.put(userId, added);
                changedUsers++;
                grantsAdded += added.size();
            }
        }
        return new BatchAdditionPlan(toAddByUser, expires, changedUsers, grantsAdded);
    }

    public MemberSyncPlan planRoleMemberReplacement(
            Set<Long> wantedUsers,
            Set<Long> lockedUsers,
            Set<Long> currentMembers
    ) {
        TreeSet<Long> late = new TreeSet<Long>(currentMembers);
        late.removeAll(lockedUsers);
        if (!late.isEmpty()) {
            return new MemberSyncPlan(late, List.of(), List.of());
        }
        List<Long> added = wantedUsers.stream().filter(u -> !currentMembers.contains(u)).toList();
        List<Long> removed = currentMembers.stream().filter(u -> !wantedUsers.contains(u)).toList();
        return new MemberSyncPlan(Set.of(), added, removed);
    }

    public DomainCopyPlan planCopyTo(
            long targetDepartmentId,
            List<PermissionSpec> sourcePermissions,
            List<PermissionSpec> targetPermissions,
            List<RoleSpec> sourceRoles,
            List<RoleSpec> targetRoles,
            Map<Long, List<Long>> sourceRolePermissionIds
    ) {
        if (domain.departmentId() == targetDepartmentId) {
            throw DomainException.bad("源部门与目标部门不能相同");
        }
        HashMap<String, Long> targetPermByCode = new HashMap<String, Long>();
        for (PermissionSpec p : targetPermissions) targetPermByCode.put(p.code(), p.id());
        ArrayList<PermissionSpec> permsToCreate = new ArrayList<PermissionSpec>();
        HashMap<Long, Long> existingMap = new HashMap<Long, Long>();
        for (PermissionSpec p : sourcePermissions) {
            Long mapped = targetPermByCode.get(p.code());
            if (mapped == null) permsToCreate.add(p);
            else existingMap.put(p.id(), mapped);
        }
        HashSet<String> existingRoleCodes = new HashSet<String>();
        for (RoleSpec r : targetRoles) existingRoleCodes.add(r.code());
        ArrayList<RoleCopyItem> rolesToCreate = new ArrayList<RoleCopyItem>();
        int rolesSkipped = 0;
        for (RoleSpec r : sourceRoles) {
            if (existingRoleCodes.contains(r.code())) {
                rolesSkipped++;
            } else {
                rolesToCreate.add(new RoleCopyItem(r, sourceRolePermissionIds.getOrDefault(r.id(), List.of())));
            }
        }
        return new DomainCopyPlan(permsToCreate, existingMap, rolesToCreate, existingMap.size(), rolesSkipped);
    }

    public SelfAccessPreparation prepareSelfAccess(List<AssignedDomainRole> assignedRoles, Instant now) {
        ArrayList<Long> usable = new ArrayList<Long>();
        ArrayList<Map<String, Object>> views = new ArrayList<Map<String, Object>>();
        for (AssignedDomainRole role : assignedRoles) {
            if (role.isEffectiveAt(now)) usable.add(role.id());
            LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", role.id());
            item.put("name", role.name());
            item.put("code", role.code());
            item.put("enabled", role.enabled());
            item.put("expiresAt", role.expiresAtView());
            views.add(item);
        }
        return new SelfAccessPreparation(usable, views);
    }

    public Map<String, Object> buildSelfAccessResult(long userId, SelfAccessPreparation prep, List<PermissionGrant> grants) {
        LinkedHashSet<String> permissionCodes = new LinkedHashSet<String>();
        for (PermissionGrant grant : grants) permissionCodes.add(grant.code());
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("userId", userId);
        result.put("departmentId", domain.departmentId());
        result.put("applicationId", domain.applicationId());
        result.put("roles", prep.roleViews());
        result.put("permissions", new ArrayList<>(permissionCodes));
        return result;
    }

    public DomainRoleAssessment assessSimulationRoles(
            boolean userEnabled,
            boolean applicationEnabled,
            boolean member,
            List<AssignedDomainRole> assignedRoles,
            Collection<Long> requestedActiveRoleIds,
            Instant now
    ) {
        ArrayList<String> issues = new ArrayList<String>();
        ArrayList<String> notices = new ArrayList<String>();
        if (!userEnabled) issues.add("用户已停用");
        if (!applicationEnabled) issues.add("软件已停用");
        if (!member) issues.add("用户不属于该部门");

        LinkedHashSet<Long> usable = new LinkedHashSet<Long>();
        for (AssignedDomainRole role : assignedRoles) {
            boolean expired = role.isExpiredAt(now);
            if (role.enabled() && !expired) {
                usable.add(role.id());
            } else if (expired) {
                notices.add("角色 " + role.code() + " 的授权已到期，不计入权限");
            } else {
                notices.add("角色 " + role.code() + " 已停用，不计入权限");
            }
        }
        LinkedHashSet<Long> active = new LinkedHashSet<Long>();
        if (requestedActiveRoleIds == null) {
            active.addAll(usable);
        } else {
            for (long roleId : requestedActiveRoleIds) {
                if (usable.contains(roleId)) {
                    active.add(roleId);
                } else {
                    issues.add("角色 " + roleId + " 不是该用户在此隔离域内已分配且启用的角色，业务系统创建上下文会被拒绝");
                }
            }
        }
        ArrayList<Map<String, Object>> views = new ArrayList<Map<String, Object>>();
        for (AssignedDomainRole role : assignedRoles) {
            LinkedHashMap<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", role.id());
            item.put("name", role.name());
            item.put("code", role.code());
            item.put("enabled", role.enabled());
            item.put("expiresAt", role.expiresAtView());
            item.put("expired", role.isExpiredAt(now));
            item.put("active", active.contains(role.id()));
            views.add(item);
        }
        return new DomainRoleAssessment(issues, notices, usable, active, views);
    }

    public Map<String, Object> buildSimulationReport(
            Map<String, Object> userView,
            Long activeDepartmentId,
            boolean applicationEnabled,
            boolean member,
            DomainRoleAssessment assessment,
            List<PermissionGrant> activeGrants,
            List<String> requestedPermissions
    ) {
        Map<String, Map<String, Object>> permissions = aggregateGrants(activeGrants);
        boolean eligible = assessment.issues().isEmpty();
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("eligible", eligible);
        result.put("issues", assessment.issues());
        result.put("notices", assessment.notices());
        result.put("user", userView);
        result.put("member", member);
        result.put("applicationEnabled", applicationEnabled);
        result.put("switchesDepartment", activeDepartmentId == null || activeDepartmentId != domain.departmentId());
        result.put("roles", assessment.roleViews());
        result.put("permissions", eligible ? new ArrayList<>(permissions.values()) : List.of());
        if (requestedPermissions != null && !requestedPermissions.isEmpty()) {
            LinkedHashMap<String, Boolean> decisions = new LinkedHashMap<String, Boolean>();
            for (String code : requestedPermissions) {
                decisions.put(code, eligible && permissions.containsKey(code));
            }
            result.put("decisions", decisions);
            result.put("allowed", decisions.values().stream().allMatch(Boolean::booleanValue));
        }
        return result;
    }

    public static String describeSetDiff(Collection<String> added, Collection<String> removed) {
        if (added.isEmpty() && removed.isEmpty()) return "未变化";
        ArrayList<String> parts = new ArrayList<String>();
        if (!added.isEmpty()) parts.add("新增 " + String.join(", ", added));
        if (!removed.isEmpty()) parts.add("移除 " + String.join(", ", removed));
        return String.join("；", parts);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> aggregateGrants(List<PermissionGrant> grants) {
        LinkedHashMap<String, Map<String, Object>> permissions = new LinkedHashMap<String, Map<String, Object>>();
        for (PermissionGrant grant : grants) {
            Map<String, Object> permission = permissions.computeIfAbsent(grant.code(), code -> {
                LinkedHashMap<String, Object> p = new LinkedHashMap<String, Object>();
                p.put("id", grant.permissionId());
                p.put("code", code);
                p.put("name", grant.name());
                p.put("resource", grant.resource());
                p.put("action", grant.action());
                p.put("grantedBy", new ArrayList<Long>());
                return p;
            });
            ((List<Long>) permission.get("grantedBy")).add(grant.roleId());
        }
        return permissions;
    }
}
