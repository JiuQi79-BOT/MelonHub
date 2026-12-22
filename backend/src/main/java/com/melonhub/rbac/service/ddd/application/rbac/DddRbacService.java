package com.melonhub.rbac.service.ddd.application.rbac;

import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddRbacService implements RbacUseCase {
    private final DddRbacCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddRbacService(DddRbacCatalog catalog) {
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
    @Transactional
    public int revokeUserSessions(long id, String actor, Collection<Long> scope) {
        return catalog.revokeUserSessions(id, actor, scope);
    }

    @Override
    @Transactional
    public void applicationRateLimit(long id, Integer perSecond, String actor) {
        catalog.applicationRateLimit(id, perSecond, actor);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> events(Long dept, Long app, Visibility visible, String actor, String action, String keyword,
                                      LocalDate from, LocalDate to, int page, int size) {
        return catalog.events(dept, app, visible, actor, action, keyword, from, to, page, size);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.melonhub.rbac.service.port.rbac.RbacUseCase.Contact contact(long id, Visibility visible) {
        return catalog.contact(id, visible);
    }
}
