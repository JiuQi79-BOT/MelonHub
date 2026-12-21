package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.service.port.constraint.ConstraintContext;
import com.melonhub.rbac.service.port.constraint.ConstraintDefinition;
import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.port.constraint.ConstraintType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R35 RBAC2 约束引擎的等价类和边界行为。 */
class R35_Rbac2ConstraintUnitTest {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("engines")
    @DisplayName("R35 基数上限恰好满足，超过上限被拒绝")
    void cardinalityUpperBoundIsChecked(ConstraintEngine engine) {
        ConstraintDefinition definition = new ConstraintDefinition(1L, ConstraintScope.USER_ROLE,
                ConstraintType.CARDINALITY, Map.of("minimum", 0, "maximum", 2), true);

        assertThat(engine.validate(List.of(definition), new ConstraintContext(1L, 1L, Set.of(10L, 11L),
                Set.of(), 1L, "grant")).violations()).isEmpty();
        assertThat(engine.validate(List.of(definition), new ConstraintContext(1L, 1L, Set.of(10L, 11L, 12L),
                Set.of(), 1L, "grant")).violations()).hasSize(1);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("engines")
    @DisplayName("R35 互斥约束拒绝 A+B 共存")
    void mutualExclusionRejectsBothRoles(ConstraintEngine engine) {
        ConstraintDefinition definition = new ConstraintDefinition(2L, ConstraintScope.USER_ROLE,
                ConstraintType.MUTUAL_EXCLUSION, Map.of("leftRoleId", 10L, "rightRoleId", 11L), true);

        assertThat(engine.validate(List.of(definition), new ConstraintContext(1L, 10L, Set.of(10L),
                Set.of(), 1L, "grant")).violations()).isEmpty();
        assertThat(engine.validate(List.of(definition), new ConstraintContext(1L, 10L, Set.of(10L, 11L),
                Set.of(), 1L, "grant")).violations()).hasSize(1);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("engines")
    @DisplayName("R35 共现约束要求角色 A 同时拥有角色 B")
    void coOccurrenceRequiresCompanionRole(ConstraintEngine engine) {
        ConstraintDefinition definition = new ConstraintDefinition(3L, ConstraintScope.USER_ROLE,
                ConstraintType.CO_OCCURRENCE, Map.of("requiredRoleId", 10L, "companionRoleId", 11L), true);

        assertThat(engine.validate(List.of(definition), new ConstraintContext(1L, 10L, Set.of(10L, 11L),
                Set.of(), 1L, "grant")).violations()).isEmpty();
        assertThat(engine.validate(List.of(definition), new ConstraintContext(1L, 10L, Set.of(10L),
                Set.of(), 1L, "grant")).violations()).hasSize(1);
    }

    record ConstraintEngine(List<ConstraintChecker> checkers) {
        record Result(List<ConstraintViolation> violations) {}
        Result validate(List<ConstraintDefinition> rules, ConstraintContext context) {
            return new Result(rules.stream().flatMap(d -> checkers.stream().filter(c -> c.supports(d.type()))
                    .flatMap(c -> c.validate(d, context).stream())).toList());
        }
    }

    static List<ConstraintEngine> engines() {
        return List.of(
                new ConstraintEngine(List.of(
                        new com.melonhub.rbac.service.structured.constraint.CardinalityChecker(),
                        new com.melonhub.rbac.service.structured.constraint.MutualExclusionChecker(),
                        new com.melonhub.rbac.service.structured.constraint.CoOccurrenceChecker())),
                new ConstraintEngine(List.of(
                        new com.melonhub.rbac.service.ddd.application.constraint.CardinalityChecker(),
                        new com.melonhub.rbac.service.ddd.application.constraint.MutualExclusionChecker(),
                        new com.melonhub.rbac.service.ddd.application.constraint.CoOccurrenceChecker())),
                new ConstraintEngine(List.of(
                        new com.melonhub.rbac.service.fullpower.application.constraint.CardinalityChecker(),
                        new com.melonhub.rbac.service.fullpower.application.constraint.MutualExclusionChecker(),
                        new com.melonhub.rbac.service.fullpower.application.constraint.CoOccurrenceChecker())));
    }
}
