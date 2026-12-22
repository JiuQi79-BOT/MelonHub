package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.service.port.constraint.ConstraintChecker;
import com.melonhub.rbac.service.port.constraint.ConstraintContext;
import com.melonhub.rbac.service.port.constraint.ConstraintDefinition;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.port.constraint.ConstraintType;
import com.melonhub.rbac.service.port.constraint.ConstraintViolation;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** R35 RBAC2 约束引擎的等价类和边界行为。 */
class R35_Rbac2ConstraintUnitTest {
    private static final long USER_ID = 1L, APPLICATION_ID = 1L;
    private static final long CARDINALITY_ROLE_ID = 1L;
    private static final long FIRST_ROLE_ID = 10L, SECOND_ROLE_ID = 11L, THIRD_ROLE_ID = 12L;
    private static final long CARDINALITY_RULE_ID = 1L, EXCLUSION_RULE_ID = 2L, COMPANION_RULE_ID = 3L;
    private static final int MINIMUM_ROLE_COUNT = 0, MAXIMUM_ROLE_COUNT = 2;
    private static final int EXPECTED_VIOLATIONS = 1;
    private static final String GRANT_OPERATION = "grant";
    private static final Set<Long> FIRST_ROLE_ONLY = Set.of(FIRST_ROLE_ID);
    private static final Set<Long> FIRST_AND_SECOND_ROLES = Set.of(FIRST_ROLE_ID, SECOND_ROLE_ID);
    private static final Set<Long> THREE_ROLES = Set.of(FIRST_ROLE_ID, SECOND_ROLE_ID, THIRD_ROLE_ID);

    private static final List<ConstraintDefinition> CARDINALITY_RULES = List.of(new ConstraintDefinition(
            CARDINALITY_RULE_ID, ConstraintScope.USER_ROLE, ConstraintType.CARDINALITY,
            Map.of("minimum", MINIMUM_ROLE_COUNT, "maximum", MAXIMUM_ROLE_COUNT), true));
    private static final List<ConstraintDefinition> EXCLUSION_RULES = List.of(new ConstraintDefinition(
            EXCLUSION_RULE_ID, ConstraintScope.USER_ROLE, ConstraintType.MUTUAL_EXCLUSION,
            Map.of("leftRoleId", FIRST_ROLE_ID, "rightRoleId", SECOND_ROLE_ID), true));
    private static final List<ConstraintDefinition> COMPANION_RULES = List.of(new ConstraintDefinition(
            COMPANION_RULE_ID, ConstraintScope.USER_ROLE, ConstraintType.CO_OCCURRENCE,
            Map.of("requiredRoleId", FIRST_ROLE_ID, "companionRoleId", SECOND_ROLE_ID), true));

    private static final ConstraintContext AT_UPPER_BOUND = new ConstraintContext(USER_ID, CARDINALITY_ROLE_ID,
            FIRST_AND_SECOND_ROLES, Set.of(), APPLICATION_ID, GRANT_OPERATION);
    private static final ConstraintContext ABOVE_UPPER_BOUND = new ConstraintContext(USER_ID, CARDINALITY_ROLE_ID,
            THREE_ROLES, Set.of(), APPLICATION_ID, GRANT_OPERATION);
    private static final ConstraintContext GRANT_FIRST_ROLE = new ConstraintContext(USER_ID, FIRST_ROLE_ID,
            FIRST_ROLE_ONLY, Set.of(), APPLICATION_ID, GRANT_OPERATION);
    private static final ConstraintContext GRANT_FIRST_ROLE_WITH_SECOND = new ConstraintContext(USER_ID, FIRST_ROLE_ID,
            FIRST_AND_SECOND_ROLES, Set.of(), APPLICATION_ID, GRANT_OPERATION);

    @ParameterizedTest
    @MethodSource("engines")
    @DisplayName("R35 基数上限恰好满足，超过上限被拒绝")
    void cardinalityUpperBoundIsChecked(ConstraintEngine engine) {
        assertThat(engine.validate(CARDINALITY_RULES, AT_UPPER_BOUND).violations()).isEmpty();
        assertThat(engine.validate(CARDINALITY_RULES, ABOVE_UPPER_BOUND).violations()).hasSize(EXPECTED_VIOLATIONS);
    }

    @ParameterizedTest
    @MethodSource("engines")
    @DisplayName("R35 互斥约束拒绝 A+B 共存")
    void mutualExclusionRejectsBothRoles(ConstraintEngine engine) {
        assertThat(engine.validate(EXCLUSION_RULES, GRANT_FIRST_ROLE).violations()).isEmpty();
        assertThat(engine.validate(EXCLUSION_RULES, GRANT_FIRST_ROLE_WITH_SECOND).violations()).hasSize(EXPECTED_VIOLATIONS);
    }

    @ParameterizedTest
    @MethodSource("engines")
    @DisplayName("R35 共现约束要求角色 A 同时拥有角色 B")
    void coOccurrenceRequiresCompanionRole(ConstraintEngine engine) {
        assertThat(engine.validate(COMPANION_RULES, GRANT_FIRST_ROLE_WITH_SECOND).violations()).isEmpty();
        assertThat(engine.validate(COMPANION_RULES, GRANT_FIRST_ROLE).violations()).hasSize(EXPECTED_VIOLATIONS);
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
