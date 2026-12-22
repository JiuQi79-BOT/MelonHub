package com.melonhub.rbac.service.port.constraint;

import java.util.*;

public interface ConstraintRepository {
    List<ConstraintDefinition> all();
    ConstraintDefinition save(ConstraintDefinition definition);
    void delete(long id);
    void lock();
    Set<Long> roles(long user);
    /** 角色静态关系快照，不包含由页面路径推导的导航节点。 */
    record Links(Set<Long> parents, Set<Long> permissions) {}
    Map<Long, Links> roleLinks();
    Set<Long> applicationPermissions(long applicationId);
    Map<Long, Set<Long>> holders(Set<Long> affectedRoles);

    /** 应用审查同时保留全局关系与应用内投影，避免对每个主体反复查询。 */
    record Sample(ConstraintScope scope, ConstraintContext complete, ConstraintContext inApplication) {}
}
