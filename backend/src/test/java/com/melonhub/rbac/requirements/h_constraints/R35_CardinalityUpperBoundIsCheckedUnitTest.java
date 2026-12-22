package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R35_CardinalityUpperBoundIsCheckedUnitTest extends R35_Rbac2ConstraintUnitFixture {
    @ParameterizedTest
    @MethodSource("engines")
    @DisplayName("R35 基数上限恰好满足，超过上限被拒绝")
    void cardinalityUpperBoundIsChecked(ConstraintEngine engine) {
        assertThat(engine.validate(CARDINALITY_RULES, AT_UPPER_BOUND).violations()).isEmpty();
        assertThat(engine.validate(CARDINALITY_RULES, ABOVE_UPPER_BOUND).violations()).hasSize(EXPECTED_VIOLATIONS);
    }
}
