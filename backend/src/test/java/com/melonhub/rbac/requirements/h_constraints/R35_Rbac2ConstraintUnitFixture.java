package com.melonhub.rbac.requirements.h_constraints;

import com.melonhub.rbac.service.port.constraint.ConstraintChecker;
import com.melonhub.rbac.service.port.constraint.ConstraintContext;
import com.melonhub.rbac.service.port.constraint.ConstraintDefinition;
import com.melonhub.rbac.service.port.constraint.ConstraintScope;
import com.melonhub.rbac.service.port.constraint.ConstraintType;
import com.melonhub.rbac.service.port.constraint.ConstraintViolation;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** R35 RBAC2 约束引擎的等价类和边界行为。 */
abstract class R35_Rbac2ConstraintUnitFixture {
    protected static final long USER_ID = 1L, APPLICATION_ID = 1L;
    protected static final long CARDINALITY_ROLE_ID = 1L;
    protected static final long FIRST_ROLE_ID = 10L, SECOND_ROLE_ID = 11L, THIRD_ROLE_ID = 12L;
    protected static final long CARDINALITY_RULE_ID = 1L, EXCLUSION_RULE_ID = 2L, COMPANION_RULE_ID = 3L;
    protected static final int MINIMUM_ROLE_COUNT = 0, MAXIMUM_ROLE_COUNT = 2;
    protected static final int EXPECTED_VIOLATIONS = 1;
    protected static final String GRANT_OPERATION = "grant";
    protected static final Set<Long> FIRST_ROLE_ONLY = Set.of(FIRST_ROLE_ID);
    protected static final Set<Long> FIRST_AND_SECOND_ROLES = Set.of(FIRST_ROLE_ID, SECOND_ROLE_ID);
    protected static final Set<Long> THREE_ROLES = Set.of(FIRST_ROLE_ID, SECOND_ROLE_ID, THIRD_ROLE_ID);

    protected static final List<ConstraintDefinition> CARDINALITY_RULES = List.of(new ConstraintDefinition(
            CARDINALITY_RULE_ID, ConstraintScope.USER_ROLE, ConstraintType.CARDINALITY,
            Map.of("minimum", MINIMUM_ROLE_COUNT, "maximum", MAXIMUM_ROLE_COUNT), true));
    protected static final List<ConstraintDefinition> EXCLUSION_RULES = List.of(new ConstraintDefinition(
            EXCLUSION_RULE_ID, ConstraintScope.USER_ROLE, ConstraintType.MUTUAL_EXCLUSION,
            Map.of("leftRoleId", FIRST_ROLE_ID, "rightRoleId", SECOND_ROLE_ID), true));
    protected static final List<ConstraintDefinition> COMPANION_RULES = List.of(new ConstraintDefinition(
            COMPANION_RULE_ID, ConstraintScope.USER_ROLE, ConstraintType.CO_OCCURRENCE,
            Map.of("requiredRoleId", FIRST_ROLE_ID, "companionRoleId", SECOND_ROLE_ID), true));

    protected static final ConstraintContext AT_UPPER_BOUND = new ConstraintContext(USER_ID, CARDINALITY_ROLE_ID,
            FIRST_AND_SECOND_ROLES, Set.of(), APPLICATION_ID, GRANT_OPERATION);
    protected static final ConstraintContext ABOVE_UPPER_BOUND = new ConstraintContext(USER_ID, CARDINALITY_ROLE_ID,
            THREE_ROLES, Set.of(), APPLICATION_ID, GRANT_OPERATION);
    protected static final ConstraintContext GRANT_FIRST_ROLE = new ConstraintContext(USER_ID, FIRST_ROLE_ID,
            FIRST_ROLE_ONLY, Set.of(), APPLICATION_ID, GRANT_OPERATION);
    protected static final ConstraintContext GRANT_FIRST_ROLE_WITH_SECOND = new ConstraintContext(USER_ID, FIRST_ROLE_ID,
            FIRST_AND_SECOND_ROLES, Set.of(), APPLICATION_ID, GRANT_OPERATION);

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
