package com.melonhub.rbac.service.port.identity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 统一身份的组织树、成员关系，以及批量授予时对用户的事务锁。 */
public interface IdentityDirectoryStore {
    record DepartmentRow(long id, String code, String name, Long parentId, boolean hasChildren) {}
    record DepartmentUserRow(String userId, String no, String name, long departmentId, String departmentName) {}

    List<IdentitySessionStore.UserRow> lockEnabledUsersByExternalIds(Collection<String> externalIds);
    Optional<Long> singleMembershipDepartment(long userId);
    boolean userBelongsToDepartment(long userId, long departmentId);
    boolean departmentExists(long departmentId);
    boolean departmentsExist(Set<Long> departmentIds);
    List<DepartmentRow> departments(String keyword, Long parentId, int page, int pageSize);
    long departmentCount(String keyword, Long parentId);
    List<DepartmentUserRow> departmentUsers(long departmentId, String keyword, int page, int pageSize);
    long departmentUserCount(long departmentId, String keyword);
}
