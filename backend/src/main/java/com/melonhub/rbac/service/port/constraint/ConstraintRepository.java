package com.melonhub.rbac.service.port.constraint;

import java.util.*;

public interface ConstraintRepository {
    List<ConstraintDefinition> all();
    ConstraintDefinition save(ConstraintDefinition definition);
    void delete(long id);
    void lock();
    Set<Long> roles(long user, long dept, long app);
    Set<Long> filter(ConstraintScope scope, Set<Long> values, long applicationId);
    Set<Long> permissions(long role);

    boolean matches(long user, long role, String grantId);
}
