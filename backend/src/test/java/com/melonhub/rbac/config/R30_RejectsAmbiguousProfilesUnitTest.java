package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class R30_RejectsAmbiguousProfilesUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 禁止同时激活冲突的 cloud 与 local Profile")
    @Test void rejectsAmbiguousProfiles() {
        MockEnvironment env = local();
        env.setActiveProfiles(CLOUD_PROFILE, LOCAL_PROFILE);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
