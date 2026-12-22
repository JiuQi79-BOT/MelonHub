package com.melonhub.rbac.service.port.constraint;

import java.util.*;

public interface ConstraintRepository {
    List<ConstraintDefinition> all();
    ConstraintDefinition save(ConstraintDefinition definition);
    void delete(long id);
    void lock();
    Set<Long> roles(long user);
    Set<Long> filter(ConstraintScope scope, Set<Long> values, long applicationId);
    Set<Long> permissions(long role);

    /** 应用审查同时保留全局关系与应用内投影，避免对每个主体反复查询。 */
    record Sample(ConstraintScope scope, ConstraintContext complete, ConstraintContext inApplication) {}
    List<Sample> samples(long applicationId);
}
