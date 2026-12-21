package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 对应需求：R30（见 doc/requirements.md）。 */
class R30_CloudTestDatabaseGuardUnitTest {
    @DisplayName("R30 云端测试守卫仅放行专用测试库且强制 TLS")
    @Test void acceptsOnlyDedicatedCloudSchemaWithTls() {
        assertThatCode(() -> CloudTestDatabaseGuard.validate("jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED", "db.example", "3306")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @DisplayName("R30 云端测试守卫连接前拦截非测试库、错端口或禁用 TLS 地址")
    @ValueSource(strings = {
        "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test_extra?sslMode=REQUIRED",
        "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED",
        "jdbc:mysql://db.example:3307/melonhub_rbac_test?sslMode=REQUIRED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=DISABLED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sessionVariables=x",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sslMode=DISABLED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test"
    })
    void rejectsUnsafeTargetsBeforeConnecting(String url) {
        assertThatThrownBy(() -> CloudTestDatabaseGuard.validate(url, "db.example", "3306")).isInstanceOf(IllegalStateException.class);
    }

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
