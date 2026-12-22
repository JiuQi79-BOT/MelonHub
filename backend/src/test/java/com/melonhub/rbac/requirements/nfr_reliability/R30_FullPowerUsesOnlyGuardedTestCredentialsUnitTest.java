package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R30 独立用例。 */
class R30_FullPowerUsesOnlyGuardedTestCredentialsUnitTest extends R30_CloudTestDatabaseGuardUnitFixture {
    @Test
    @DisplayName("R30 测试进程忽略运行时业务库的响应式连接配置")
    void fullPowerUsesOnlyGuardedTestCredentials() {
        try (org.springframework.context.support.GenericApplicationContext context =
                     new org.springframework.context.support.GenericApplicationContext()) {
            org.springframework.mock.env.MockEnvironment env = new org.springframework.mock.env.MockEnvironment()
                    .withProperty("TEST_DB_TARGET", "local").withProperty("LOCAL_DB_HOST", "127.0.0.1")
                    .withProperty("LOCAL_DB_PORT", "23371").withProperty("TEST_DB_USERNAME", "fixture")
                    .withProperty("TEST_DB_PASSWORD", "test-only")
                    .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:23371/melonhub_rbac_test?sslMode=REQUIRED")
                    .withProperty("melonhub.fullpower.r2dbc-url", "r2dbc:mysql://example.invalid/other")
                    .withProperty("melonhub.fullpower.r2dbc-username", "other")
                    .withProperty("melonhub.fullpower.r2dbc-password", "other");
            context.setEnvironment(env);
            new CloudTestDatabaseGuard().initialize(context);
            assertThat(env.getProperty("melonhub.fullpower.r2dbc-url")).isEmpty();
            assertThat(env.getProperty("melonhub.fullpower.r2dbc-username")).isEqualTo("fixture");
            assertThat(env.getProperty("melonhub.fullpower.r2dbc-password")).isEqualTo("test-only");
        }
    }
}
