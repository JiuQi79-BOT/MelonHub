package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R35_MutualExclusionRejectsBothRolesUnitTest extends R35_Rbac2ConstraintUnitFixture {
    @ParameterizedTest
    @MethodSource("engines")
    @DisplayName("R35 互斥约束拒绝 A+B 共存")
    void mutualExclusionRejectsBothRoles(ConstraintEngine engine) {
        assertThat(engine.validate(EXCLUSION_RULES, GRANT_FIRST_ROLE).violations()).isEmpty();
        assertThat(engine.validate(EXCLUSION_RULES, GRANT_FIRST_ROLE_WITH_SECOND).violations()).hasSize(EXPECTED_VIOLATIONS);
    }
}
