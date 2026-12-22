package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class R30_TestsRequireAnExplicitLocalTargetAndTheIsolatedSchemaUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 test 配置强制显式目标并锁定独立测试库 melonhub_rbac_test")
    @Test void testsRequireAnExplicitLocalTargetAndTheIsolatedSchema() {
        MockEnvironment env = local();
        env.setActiveProfiles(TEST_PROFILE);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
        env.setProperty(TARGET, LOCAL_PROFILE);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
        env.setProperty(JDBC_URL, TEST_URL);
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
        env.setProperty(TARGET, INVALID_TARGET);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
