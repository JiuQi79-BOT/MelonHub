package com.melonhub.rbac.service.port.constraint;

import java.util.Optional;

/** 单一 RBAC2 约束类型的校验扩展点。 */
public interface ConstraintChecker {
    boolean supports(ConstraintType type);

    Optional<ConstraintViolation> validate(ConstraintDefinition definition, ConstraintContext context);
}
