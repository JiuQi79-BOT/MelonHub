package com.melonhub.rbac.service.port.constraint;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 通过 SPI 收集 checker 的 RBAC2 校验引擎，不按类型写分支。 */
public final class ConstraintEngine {
    private final List<ConstraintChecker> checkers;

    public ConstraintEngine(List<ConstraintChecker> checkers) {
        this.checkers = List.copyOf(checkers);
    }

    /** 创建内置三种约束类型的引擎。 */
    public static ConstraintEngine withDefaults() {
        return new ConstraintEngine(List.of(new CardinalityChecker(), new MutualExclusionChecker(),
                new CoOccurrenceChecker()));
    }

    /** 校验当前关系快照并返回全部失败项。 */
    public Result validate(List<ConstraintDefinition> definitions, ConstraintContext context) {
        List<ConstraintViolation> violations = new ArrayList<>();
        for (ConstraintDefinition definition : definitions) {
            if (!definition.enabled()) continue;
            checkers.stream()
                    .filter(checker -> checker.supports(definition.type()))
                    .findFirst()
                    .flatMap(checker -> checker.validate(definition, context))
                    .ifPresent(violations::add);
        }
            return new Result(violations);
    }

    /** 约束校验结果。 */
    public record Result(List<ConstraintViolation> violations) {
        public Result {
            violations = List.copyOf(violations);
        }
    }

    private static final class CardinalityChecker implements ConstraintChecker {
        @Override
        public boolean supports(ConstraintType type) {
            return type == ConstraintType.CARDINALITY;
        }

        @Override
        public java.util.Optional<ConstraintViolation> validate(ConstraintDefinition definition,
                                                                  ConstraintContext context) {
            SetView values = definition.scope() == ConstraintScope.USER_ROLE
                    ? new SetView(context.roleIds().size()) : new SetView(context.permissionIds().size());
            int minimum = integer(definition.params(), "minimum", 0);
            int maximum = integer(definition.params(), "maximum", Integer.MAX_VALUE);
            if (values.size < minimum || values.size > maximum) {
                return java.util.Optional.of(new ConstraintViolation(definition.id(), "CONSTRAINT_CARDINALITY",
                        "关系数量不满足基数约束"));
            }
            return java.util.Optional.empty();
        }
    }

    private static final class MutualExclusionChecker implements ConstraintChecker {
        @Override
        public boolean supports(ConstraintType type) {
            return type == ConstraintType.MUTUAL_EXCLUSION;
        }

        @Override
        public java.util.Optional<ConstraintViolation> validate(ConstraintDefinition definition,
                                                                  ConstraintContext context) {
            if (definition.scope() == ConstraintScope.USER_ROLE) {
                long left = number(definition.params(), "leftRoleId");
                long right = number(definition.params(), "rightRoleId");
                if (context.roleIds().contains(left) && context.roleIds().contains(right)) {
                    return java.util.Optional.of(new ConstraintViolation(definition.id(), "CONSTRAINT_MUTUAL_EXCLUSION",
                            "互斥角色不能同时存在"));
                }
            }
            return java.util.Optional.empty();
        }
    }

    private static final class CoOccurrenceChecker implements ConstraintChecker {
        @Override
        public boolean supports(ConstraintType type) {
            return type == ConstraintType.CO_OCCURRENCE;
        }

        @Override
        public java.util.Optional<ConstraintViolation> validate(ConstraintDefinition definition,
                                                                  ConstraintContext context) {
            if (definition.scope() == ConstraintScope.USER_ROLE) {
                long required = number(definition.params(), "requiredRoleId");
                long companion = number(definition.params(), "companionRoleId");
                if (context.roleIds().contains(required) && !context.roleIds().contains(companion)) {
                    return java.util.Optional.of(new ConstraintViolation(definition.id(), "CONSTRAINT_CO_OCCURRENCE",
                            "角色必须同时拥有共现角色"));
                }
            }
            return java.util.Optional.empty();
        }
    }

    private static int integer(Map<String, Object> params, String key, int fallback) {
        Object value = params.get(key);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static long number(Map<String, Object> params, String key) {
        Object value = params.get(key);
        return value instanceof Number number ? number.longValue() : Long.MIN_VALUE;
    }

    private record SetView(int size) {
    }
}
