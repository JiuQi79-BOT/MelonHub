package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class R30_FullPowerUsesOnlyGuardedTestCredentialsUnitTest extends R30_CloudTestDatabaseGuardUnitFixture {
    @Test
    @DisplayName("R30 测试进程忽略运行时业务库的响应式连接配置")
    void fullPowerUsesOnlyGuardedTestCredentials() {
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            MockEnvironment env = new MockEnvironment();
            LOCAL_FIXTURE.forEach(env::setProperty);
            context.setEnvironment(env);
            new CloudTestDatabaseGuard().initialize(context);
            assertThat(env.getProperty(R2DBC_URL)).isEmpty();
            assertThat(env.getProperty(R2DBC_USERNAME)).isEqualTo(TEST_USERNAME);
            assertThat(env.getProperty(R2DBC_PASSWORD)).isEqualTo(TEST_PASSWORD);
        }
    }
}
