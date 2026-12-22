package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** R30 独立用例。 */
class R30_TestsRequireAnExplicitLocalTargetAndTheIsolatedSchemaUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 test 配置强制显式目标并锁定独立测试库 melonhub_rbac_test")
    @Test
    void testsRequireAnExplicitLocalTargetAndTheIsolatedSchema() {
        MockEnvironment env = local();
        env.setActiveProfiles("test");
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
        env.setProperty("TEST_DB_TARGET", "local");
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
        env.setProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED");
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
        env.setProperty("TEST_DB_TARGET", "automatic");
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
