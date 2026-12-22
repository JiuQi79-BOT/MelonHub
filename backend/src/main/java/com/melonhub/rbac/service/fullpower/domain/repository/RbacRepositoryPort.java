package com.melonhub.rbac.service.fullpower.domain.repository;

import com.melonhub.rbac.service.fullpower.domain.value.DomainVisibility;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 核心 RBAC 限界上下文的领域仓储端口（零 Spring/JPA 依赖）。
 */
public interface RbacRepositoryPort {
    record AuditQuery(
            Long departmentId,
            Long applicationId,
            DomainVisibility visibility,
            String actor,
            String action,
            String keyword,
            Instant from,
            Instant to
    ) {}

    boolean healthy();

    void recordAudit(String actor, String action, String target, Long departmentId, Long applicationId, String detail, String sourceIp);

    boolean departmentExists(long id);

    boolean applicationExists(long id);

    Optional<String[]> entityLabel(String table, long id);

    List<Map<String, Object>> departments(Collection<Long> visibleDepartments);

    long createDepartment(String name, String code);

    int updateDepartment(long id, String name, String code);

    long[] departmentUsage(long id);

    int deleteDepartment(long id);

    List<Map<String, Object>> applications(Collection<Long> visibleApplications);

    Optional<Map<String, Object>> applicationRow(long id);

    boolean applicationEnabled(long id);

    long createApplication(String name, String code, String description, String owner);

    int updateApplication(long id, String name, String code, String description, String owner);

    int updateApplicationStatus(long id, boolean enabled);

    long[] applicationUsage(long id);

    int deleteApplication(long id);

    boolean lockApplication(long id);

    int lockedActiveKeyCount(long applicationId);

    List<Map<String, Object>> applicationKeys(long applicationId);

    Optional<String> applicationKeyName(long applicationId, long keyId);

    long createApplicationKey(long applicationId, String name, String prefix, String hash, String actor, Instant expiresAt);

    int revokeApplicationKey(long applicationId, long keyId);

    int revokeAllApplicationKeys(long applicationId);

    int updateApplicationRateLimit(long id, Integer perSecond);

    PageSlice users(String keyword, Long departmentId, Boolean enabled, Collection<Long> visibleDepartments, int page, int size);

    List<Map<String, Object>> memberships(Collection<Long> userIds);

    List<Map<String, Object>> departmentUsers(long departmentId);

    Optional<Map<String, Object>> user(long id);

    Optional<String> lockUser(long id);

    Optional<Long> lockUserByExternalId(String externalId);

    Optional<Long> userIdByExternalId(String externalId);

    Set<Long> lockUsers(Collection<Long> ids);

    long createUser(String name, String externalId, String email, String position, String telephone);
    default long createUser(String name, String externalId, String email) {
        return createUser(name, externalId, email, null, null);
    }

    void updateUser(long id, String name, String externalId, String email, boolean bumpVersion);

    void updateUserProfile(long id, String name, String email, String position, String telephone);
    default void updateUserProfile(long id, String name, String email) {
        updateUserProfile(id, name, email, null, null);
    }

    void updateUserStatus(long id, boolean enabled);

    void invalidateUser(long id);

    void deleteUser(long id);

    List<Long> userDepartments(long userId);

    List<Long> lockedUserDepartments(long userId);

    boolean isMember(long userId, long departmentId);

    void addMembership(long userId, long departmentId);

    void removeMembership(long userId, long departmentId);

    PageSlice auditEvents(AuditQuery query, int page, int size);

    List<Map<String, Object>> departmentIdsByCodes(Collection<String> codes);

    Optional<String> telephone(long userId);

    List<Map<String, Object>> lapsedAssignments(int limit);

    int deleteLapsedAssignment(long userId, long roleId);
}
