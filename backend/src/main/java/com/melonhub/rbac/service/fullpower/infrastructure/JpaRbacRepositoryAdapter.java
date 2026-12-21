package com.melonhub.rbac.service.fullpower.infrastructure;

import java.sql.Timestamp;
import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.service.fullpower.domain.value.DomainVisibility;

import com.melonhub.rbac.dao.RbacDao.AuditFilter;

import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.service.fullpower.domain.repository.PageSlice;
import com.melonhub.rbac.service.fullpower.domain.repository.RbacRepositoryPort;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** DDD 基础设施适配器：将 {@link RbacRepositoryPort} 桥接到共享的 JPA {@link RbacDao}。 */
@Component
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class JpaRbacRepositoryAdapter implements RbacRepositoryPort {
    private final RbacDao dao;

    public JpaRbacRepositoryAdapter(RbacDao dao) {
        this.dao = dao;
    }

    @Override public boolean healthy() { return dao.healthy(); }
    @Override public void recordAudit(String actor, String action, String target, Long departmentId, Long applicationId, String detail, String sourceIp) {
        dao.audit(actor, action, target, departmentId, applicationId, detail, sourceIp);
    }
    @Override public boolean departmentExists(long id) { return dao.departmentExists(id); }
    @Override public boolean applicationExists(long id) { return dao.applicationExists(id); }
    @Override public Optional<String[]> entityLabel(String table, long id) { return dao.label(table, id); }
    @Override public List<Map<String, Object>> departments(Collection<Long> visibleDepartments) { return dao.departments(visibleDepartments); }
    @Override public long createDepartment(String name, String code) { return dao.createDepartment(name, code); }
    @Override public int updateDepartment(long id, String name, String code) { return dao.updateDepartment(id, name, code); }
    @Override public long[] departmentUsage(long id) { return dao.departmentUsage(id); }
    @Override public int deleteDepartment(long id) { return dao.deleteDepartment(id); }
    @Override public List<Map<String, Object>> applications(Collection<Long> visibleApplications) { return dao.applications(visibleApplications); }
    @Override public Optional<Map<String, Object>> applicationRow(long id) { return dao.applicationRow(id); }
    @Override public boolean applicationEnabled(long id) { return dao.applicationEnabled(id); }
    @Override public long createApplication(String name, String code, String description, String owner) { return dao.createApplication(name, code, description, owner); }
    @Override public int updateApplication(long id, String name, String code, String description, String owner) { return dao.updateApplication(id, name, code, description, owner); }
    @Override public int updateApplicationStatus(long id, boolean enabled) { return dao.applicationStatus(id, enabled); }
    @Override public long[] applicationUsage(long id) { return dao.applicationUsage(id); }
    @Override public int deleteApplication(long id) { return dao.deleteApplication(id); }
    @Override public boolean lockApplication(long id) { return dao.lockApplication(id); }
    @Override public int lockedActiveKeyCount(long applicationId) { return (int) dao.lockedActiveKeyCount(applicationId); }
    @Override public List<Map<String, Object>> applicationKeys(long applicationId) { return dao.keys(applicationId); }
    @Override public Optional<String> applicationKeyName(long applicationId, long keyId) { return dao.keyName(applicationId, keyId); }
    @Override public long createApplicationKey(long applicationId, String name, String prefix, String hash, String actor, Instant expiresAt) {
        return dao.createKey(applicationId, name, prefix, hash, actor, ts(expiresAt));
    }
    @Override public int revokeApplicationKey(long applicationId, long keyId) { return dao.revokeKey(applicationId, keyId); }
    @Override public int revokeAllApplicationKeys(long applicationId) { return dao.revokeAllKeys(applicationId); }
    @Override public int updateApplicationRateLimit(long id, Integer perSecond) { return dao.setRateLimit(id, perSecond); }
    @Override public PageSlice users(String keyword, Long departmentId, Boolean enabled, Collection<Long> visibleDepartments, int page, int size) {
        com.melonhub.rbac.dao.RbacDao.Page p = dao.users(keyword, departmentId, enabled, visibleDepartments, page, size);
        return new PageSlice(p.items(), p.total());
    }
    @Override public List<Map<String, Object>> memberships(Collection<Long> userIds) { return dao.memberships(userIds); }
    @Override public List<Map<String, Object>> departmentUsers(long departmentId) { return dao.departmentUsers(departmentId); }
    @Override public Optional<Map<String, Object>> user(long id) { return dao.user(id); }
    @Override public Optional<String> lockUser(long id) { return dao.lockUser(id); }
    @Override public Optional<Long> lockUserByExternalId(String externalId) { return dao.lockUserByExternal(externalId); }
    @Override public Optional<Long> userIdByExternalId(String externalId) { return dao.userIdByExternal(externalId); }
    @Override public Set<Long> lockUsers(Collection<Long> ids) { return new LinkedHashSet<>(dao.lockUsers(ids)); }
    @Override public long createUser(String name, String externalId, String email, String position, String telephone) {
        return dao.createUser(name, externalId, email, position, telephone);
    }
    @Override public void updateUser(long id, String name, String externalId, String email, boolean bumpVersion) { dao.updateUser(id, name, externalId, email, bumpVersion); }
    @Override public void updateUserProfile(long id, String name, String email, String position, String telephone) {
        dao.updateProfile(id, name, email, position, telephone);
    }
    @Override public void updateUserStatus(long id, boolean enabled) { dao.userStatus(id, enabled); }
    @Override public void invalidateUser(long id) { dao.invalidateUser(id); }
    @Override public void deleteUser(long id) { dao.deleteUser(id); }
    @Override public List<Long> userDepartments(long userId) { return dao.userDepartments(userId); }
    @Override public List<Long> lockedUserDepartments(long userId) { return dao.lockedUserDepartments(userId); }
    @Override public boolean isMember(long userId, long departmentId) { return dao.member(userId, departmentId); }
    @Override public void addMembership(long userId, long departmentId) { dao.addMembership(userId, departmentId); }
    @Override public void removeMembership(long userId, long departmentId) { dao.removeMembership(userId, departmentId); }
    @Override public PageSlice auditEvents(AuditQuery query, int page, int size) {
        AuditFilter filter = new RbacDao.AuditFilter(query.departmentId(), query.applicationId(), toVisibility(query.visibility()),
                query.actor(), query.action(), query.keyword(), ts(query.from()), ts(query.to()));
        com.melonhub.rbac.dao.RbacDao.Page p = dao.events(filter, page, size);
        return new PageSlice(p.items(), p.total());
    }
    @Override public List<Map<String, Object>> departmentIdsByCodes(Collection<String> codes) { return dao.departmentIdsByCodes(codes); }

    @Override public Optional<String> telephone(long userId) { return dao.telephone(userId); }

    @Override public List<Map<String, Object>> lapsedAssignments(int limit) { return dao.lapsedAssignments(limit); }

    @Override public int deleteLapsedAssignment(long userId, long roleId) { return dao.deleteLapsedAssignment(userId, roleId); }

    static Timestamp ts(Instant value) { return value == null ? null : Timestamp.from(value); }
    static Visibility toVisibility(DomainVisibility v) {
        return v == null ? Visibility.ALL : new Visibility(v.applications(), v.departments());
    }
}
