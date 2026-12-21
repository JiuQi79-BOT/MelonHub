package com.melonhub.rbac.service.ddd.domain.model;

import com.melonhub.rbac.service.port.constraint.*;
import java.util.*;
import java.util.function.Function;

/** 只对拟提交的关系快照作判断，不执行持久化。 */
public record RoleAggregate(List<ConstraintDefinition> rules,
        Function<ConstraintDefinition, ConstraintContext> projected) {
    public List<ConstraintViolation> checkConstraints(List<ConstraintChecker> checkers) {
        List<ConstraintViolation> violations = new ArrayList<>();
        for (ConstraintDefinition rule : rules) {
            ConstraintChecker checker = checkers.stream().filter(c -> c.supports(rule.type())).findFirst().orElse(null);
            if (checker == null || !checker.accepts(rule)) {
                violations.add(new ConstraintViolation(rule.id(), "CONSTRAINT_INVALID", "约束未注册或参数无效"));
                continue;
            }
            checker.validate(rule, projected.apply(rule)).ifPresent(violations::add);
        }
        return violations;
    }
}
