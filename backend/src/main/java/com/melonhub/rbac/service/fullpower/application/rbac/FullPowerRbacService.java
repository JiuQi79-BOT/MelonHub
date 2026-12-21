package com.melonhub.rbac.service.fullpower.application.rbac;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.fullpower.domain.model.DomainAuthorizationAggregate;
import com.melonhub.rbac.service.fullpower.domain.model.UserMembershipAggregate;
import com.melonhub.rbac.service.fullpower.domain.value.GrantDuration;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：部门、软件、API Key、用户与部门归属、隔离域角色/权限/成员授权、跨部门复制与权限诊断。
 * 业务不变量分别委托给 {@link UserMembershipAggregate}、{@link DomainAuthorizationAggregate} 与 {@link GrantDuration}。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerRbacService implements RbacUseCase {
    private final RbacCatalogService catalog;

    public FullPowerRbacService(RbacCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public Map<String, Object> health() {
        return catalog.health();
    }

    @Override
    public void audit(String actor, String action, String target, Long department, Long app, String detail) {
        catalog.audit(actor, action, target, department, app, detail);
    }

    @Override
    public void domain(long dept, long app) {
        catalog.domain(dept, app);
    }

    @Override
    public void scoped(String table, long id, long dept, long app) {
        catalog.scoped(table, id, dept, app);
    }

    @Override
    public List<Map<String, Object>> departments(Collection<Long> visible) {
        return catalog.departments(visible);
    }

    @Override
    @Transactional
    public long department(Requests.Department body, Long id, String actor) {
        return catalog.department(body, id, actor);
    }

    @Override
    @Transactional
    public void deleteDepartment(long id, String actor) {
        catalog.deleteDepartment(id, actor);
    }

    @Override
    public List<Map<String, Object>> applications(Collection<Long> visible) {
        return catalog.applications(visible);
    }

    @Override
    @Transactional
    public Map<String, Object> application(Requests.Application body, String actor) {
        return catalog.application(body, actor);
    }

    @Override
    @Transactional
    public long updateApplication(long id, Requests.Application body, String actor) {
        return catalog.updateApplication(id, body, actor);
    }

    @Override
    @Transactional
    public void applicationStatus(long id, boolean enabled, String actor) {
        catalog.applicationStatus(id, enabled, actor);
    }

    @Override
    @Transactional
    public void deleteApplication(long id, String actor) {
        catalog.deleteApplication(id, actor);
    }

    @Override
    public List<Map<String, Object>> keys(long app) {
        return catalog.keys(app);
    }

    @Override
    @Transactional
    public Map<String, Object> createKey(long app, Requests.ApiKey body, String actor) {
        return catalog.createKey(app, body, actor);
    }

    @Override
    @Transactional
    public void revokeKey(long app, long key, String actor) {
        catalog.revokeKey(app, key, actor);
    }

    @Override
    @Transactional
    public String rotateKey(long app, String actor) {
        return catalog.rotateKey(app, actor);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> users(String keyword, Long department, Boolean enabled, Collection<Long> visibleDepartments,
                                     int page, int size) {
        return catalog.users(keyword, department, enabled, visibleDepartments, page, size);
    }

    @Override
    public List<Map<String, Object>> departmentUsers(long dept) {
        return catalog.departmentUsers(dept);
    }

    @Override
    @Transactional
    public long user(Requests.User body, Long id, String actor) {
        return catalog.user(body, id, actor);
    }

    @Override
    @Transactional
    public long user(Requests.User body, Long id, String actor, Collection<Long> scope) {
        return catalog.user(body, id, actor, scope);
    }

    @Override
    @Transactional
    public void userStatus(long id, boolean enabled, String actor) {
        catalog.userStatus(id, enabled, actor);
    }

    @Override
    @Transactional
    public void userStatus(long id, boolean enabled, String actor, Collection<Long> scope) {
        catalog.userStatus(id, enabled, actor, scope);
    }

    @Override
    @Transactional
    public void deleteUser(long id, String actor, Collection<Long> scope) {
        catalog.deleteUser(id, actor, scope);
    }

    @Override
    public String lockOwnedUser(long id, Collection<Long> scope) {
        return catalog.lockOwnedUser(id, scope);
    }

    @Override
    public Map<String, Object> userAccess(long id, Visibility visible) {
        return catalog.userAccess(id, visible);
    }

    @Override
    @Transactional
    public int revokeUserContexts(long id, String actor, Collection<Long> scope) {
        return catalog.revokeUserContexts(id, actor, scope);
    }

    @Override
    public List<Map<String, Object>> roles(long dept, long app) {
        return catalog.roles(dept, app);
    }

    @Override
    @Transactional
    public void roleParents(long role, long dept, long app, List<Long> parents, String actor) {
        catalog.roleParents(role, dept, app, parents, actor);
    }

    @Override
    @Transactional
    public long role(Requests.Role body, Long id, long dept, long app, String actor) {
        return catalog.role(body, id, dept, app, actor);
    }

    @Override
    @Transactional
    public void roleStatus(long id, long dept, long app, boolean enabled, String actor) {
        catalog.roleStatus(id, dept, app, enabled, actor);
    }

    @Override
    @Transactional
    public void deleteRole(long id, long dept, long app, String actor) {
        catalog.deleteRole(id, dept, app, actor);
    }

    @Override
    public List<Map<String, Object>> permissions(long dept, long app) {
        return catalog.permissions(dept, app);
    }

    @Override
    @Transactional
    public long permission(Requests.Permission body, Long id, long dept, long app, String actor) {
        return catalog.permission(body, id, dept, app, actor);
    }

    @Override
    @Transactional
    public void deletePermission(long id, long dept, long app, String actor) {
        catalog.deletePermission(id, dept, app, actor);
    }

    @Override
    @Transactional
    public void rolePermissions(long role, long dept, long app, List<Long> permissions, String actor) {
        catalog.rolePermissions(role, dept, app, permissions, actor);
    }

    @Override
    public List<Map<String, Object>> roleMembers(long role, long dept, long app) {
        return catalog.roleMembers(role, dept, app);
    }

    @Override
    public void roleMembers(long role, long dept, long app, List<Long> users, String actor) {
        catalog.roleMembers(role, dept, app, users, actor);
    }

    @Override
    public Map<String, Object> assignments(long user, long dept, long app) {
        return catalog.assignments(user, dept, app);
    }

    @Override
    public Map<String, Object> domainAssignments(long dept, long app, String keyword, int page, int size) {
        return catalog.domainAssignments(dept, app, keyword, page, size);
    }

    @Override
    @Transactional
    public Map<String, Object> addUserRoles(long dept, long app, Requests.BatchUserRoles body, String actor) {
        return catalog.addUserRoles(dept, app, body, actor);
    }

    @Override
    @Transactional
    public void userRoles(long user, long dept, long app, List<Long> roles, String actor) {
        catalog.userRoles(user, dept, app, roles, actor);
    }

    @Override
    @Transactional
    public void userRoles(long user, long dept, long app, List<Long> roles, Integer expiresInDays, String actor) {
        catalog.userRoles(user, dept, app, roles, expiresInDays, actor);
    }

    @Override
    @Transactional
    public void userRoles(long user, long dept, long app, List<Long> roles, Integer expiresInDays,
                          List<Requests.RoleExpiry> expiries, String actor) {
        catalog.userRoles(user, dept, app, roles, expiresInDays, expiries, actor);
    }

    @Override
    @Transactional
    public void applicationRateLimit(long id, Integer perSecond, String actor) {
        catalog.applicationRateLimit(id, perSecond, actor);
    }

    @Override
    @Transactional
    public Map<String, Object> copyDomain(Requests.DomainCopy body, String actor) {
        return catalog.copyDomain(body, actor);
    }

    @Override
    public Map<String, Object> simulate(Requests.Simulation body) {
        return catalog.simulate(body);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> events(Long dept, Long app, Visibility visible, String actor, String action, String keyword,
                                      LocalDate from, LocalDate to, int page, int size) {
        return catalog.events(dept, app, visible, actor, action, keyword, from, to, page, size);
    }

    @Override
    public Map<String, Object> overview(long dept, long app) {
        return catalog.overview(dept, app);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.melonhub.rbac.service.port.rbac.RbacUseCase.Contact contact(long id, Visibility visible) {
        return catalog.contact(id, visible);
    }
}
