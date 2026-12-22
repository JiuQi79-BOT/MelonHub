package com.melonhub.rbac.security;

import com.melonhub.rbac.service.port.common.Visibility;
import java.util.Collection;
import java.util.Set;

/**
 * Authenticated console operator. Features come from effective application permissions. Object visibility comes from
 * the account: the departments and applications it is limited to. root is a top of the administrator tree, kind is
 * MANAGER or DEPARTMENT. Application scope does not confer rights over organization users.
 */
public record AdminPrincipal(long id, String username, String displayName, String role, String roleName, Set<AdminFunction> functions,
                             boolean root, String kind, boolean allDepartments, Set<Long> departmentIds,
                             boolean allApplications, Set<Long> applicationIds) {
    /** Codes of the built-in roles created by V6. */
    public static final String SUPER_ADMIN = "SUPER_ADMIN";
    public static final String ADMIN = "ADMIN";
    public static final String APP_ADMIN = "APP_ADMIN";
    public static final String DEPARTMENT_ADMIN = "DEPARTMENT_ADMIN";
    public static final String AUDITOR = "AUDITOR";
    /** Kinds of account in the administrator tree. */
    public static final String MANAGER = "MANAGER";
    public static final String DEPARTMENT = "DEPARTMENT";

    /** Whether the role grants the function. */
    public boolean has(AdminFunction function) { return functions.contains(function); }
    public boolean applicationOnly() { return APP_ADMIN.equals(role) && !allApplications; }
    public boolean canUse(AdminFunction function) {
        if (applicationOnly() && function.organizationOnly()) return false;
        return has(function) && (!function.platformWide() || allDepartments)
                && (!function.platformAdminOnly() || SUPER_ADMIN.equals(role) || ADMIN.equals(role));
    }
    public boolean canAccessApplication(long application) { return allApplications || applicationIds.contains(application); }
    public boolean canAccessDepartment(long department) { return !applicationOnly() && (allDepartments || departmentIds.contains(department)); }
    /** The applications this operator may see, or null when it is not limited. */
    public Collection<Long> visibleApplications() { return allApplications ? null : applicationIds; }
    /** The departments this operator may see, or null when it is not limited. */
    public Collection<Long> visibleDepartments() { return applicationOnly() ? Set.of() : allDepartments ? null : departmentIds; }
    /** An application operator may read its own application's audits, including rows tagged with a department. */
    public Visibility auditVisibility() { return new Visibility(visibleApplications(), allDepartments ? null : departmentIds); }
    public Visibility visibility() { return new Visibility(visibleApplications(), visibleDepartments()); }
    public String actor() { return username; }
}
