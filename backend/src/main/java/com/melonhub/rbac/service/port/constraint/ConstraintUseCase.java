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

    /** 以待保存的关系替换单个角色，连同受影响的子角色和用户一起检查。 */
    void validateRoleChange(long roleId, Set<Long> parents, Set<Long> permissions);

}
