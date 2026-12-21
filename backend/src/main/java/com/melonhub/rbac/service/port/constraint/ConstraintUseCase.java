package com.melonhub.rbac.service.port.constraint;

import java.util.*;

public interface ConstraintUseCase {
    record ConstraintCommand(ConstraintScope scope, ConstraintType type, Map<String, Object> params, boolean enabled) {}
    record ConstraintResult(List<ConstraintDefinition> rules, List<ConstraintViolation> violations) {}
    List<ConstraintDefinition> list();
    ConstraintDefinition save(Long id, ConstraintCommand command, String actor);
    ConstraintDefinition enable(long id, boolean enabled, String actor);
    void delete(long id, String actor);
    ConstraintResult status(Long userId, Long roleId, Long applicationId);
    void validate(ConstraintScope scope, ConstraintContext context);
    void domainRoles(long user, long department, long application, Collection<Long> add, Collection<Long> remove);

    record ReviewGrant(long user, long department, long role, String grantId) {}
    void review(long application, List<ReviewGrant> revocations);
}
