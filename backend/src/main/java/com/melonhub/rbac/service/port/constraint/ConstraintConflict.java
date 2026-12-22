package com.melonhub.rbac.service.port.constraint;

import java.util.List;

/** 冲突时返回所有失败的定义 ID，不携带关系内容。 */
public final class ConstraintConflict extends RuntimeException {
    private final List<ConstraintViolation> violations;
    public ConstraintConflict(List<ConstraintViolation> violations) {
        super(violations.get(0).message());
        this.violations = List.copyOf(violations);
    }
    public List<ConstraintViolation> violations() { return violations; }
}
