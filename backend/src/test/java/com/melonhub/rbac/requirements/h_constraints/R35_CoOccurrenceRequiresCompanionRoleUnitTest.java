package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R35_CoOccurrenceRequiresCompanionRoleUnitTest extends R35_Rbac2ConstraintUnitFixture {
    @ParameterizedTest
    @MethodSource("engines")
    @DisplayName("R35 共现约束要求角色 A 同时拥有角色 B")
    void coOccurrenceRequiresCompanionRole(ConstraintEngine engine) {
        assertThat(engine.validate(COMPANION_RULES, GRANT_FIRST_ROLE_WITH_SECOND).violations()).isEmpty();
        assertThat(engine.validate(COMPANION_RULES, GRANT_FIRST_ROLE).violations()).hasSize(EXPECTED_VIOLATIONS);
    }
}
