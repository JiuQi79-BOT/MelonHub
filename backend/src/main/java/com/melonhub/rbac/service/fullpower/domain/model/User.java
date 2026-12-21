package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.service.fullpower.domain.collaboration.ConstraintDependencies;
import java.util.*;
import java.util.function.*;

/** 自行加载适用的约束，并在所属对象内检验变更。 */
public final class User {
    private final ConstraintDependencies dependencies;

    public User(ConstraintDependencies dependencies) { this.dependencies = dependencies; }

    public ConstraintUseCase.ConstraintResult checkConstraints(Predicate<ConstraintDefinition> applies,
            Function<ConstraintDefinition, ConstraintContext> projected) {
        List<ConstraintDefinition> rules = dependencies.repository().all().stream().filter(applies).toList();
        List<ConstraintChecker> checkers = dependencies.checkers();
        List<ConstraintViolation> violations = new ArrayList<>();
        for (ConstraintDefinition rule : rules) {
            ConstraintChecker checker = checkers.stream().filter(c -> c.supports(rule.type())).findFirst().orElse(null);
            if (checker == null || !checker.accepts(rule)) {
                violations.add(new ConstraintViolation(rule.id(), "CONSTRAINT_INVALID", "约束未注册或参数无效"));
                continue;
            }
            checker.validate(rule, projected.apply(rule)).ifPresent(violations::add);
        }
        return new ConstraintUseCase.ConstraintResult(rules, violations);
    }
}
