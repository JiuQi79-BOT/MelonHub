package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;

/** 对应需求：R30（见 doc/requirements.md）。 */
class R30_CloudTestDatabaseGuardUnitTest {
    private static final String CLOUD_HOST = "db.example", CLOUD_PORT = "3306";
    private static final String CLOUD_URL = "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED";
    private static final String TEST_USERNAME = "fixture", TEST_PASSWORD = "test-only";
    private static final String R2DBC_URL = "melonhub.fullpower.r2dbc-url";
    private static final String R2DBC_USERNAME = "melonhub.fullpower.r2dbc-username";
    private static final String R2DBC_PASSWORD = "melonhub.fullpower.r2dbc-password";
    private static final Map<String, String> LOCAL_FIXTURE = Map.of(
            "TEST_DB_TARGET", "local", "LOCAL_DB_HOST", "127.0.0.1", "LOCAL_DB_PORT", "23371",
            "TEST_DB_USERNAME", TEST_USERNAME, "TEST_DB_PASSWORD", TEST_PASSWORD,
            "spring.datasource.url", "jdbc:mysql://127.0.0.1:23371/melonhub_rbac_test?sslMode=REQUIRED",
            R2DBC_URL, "r2dbc:mysql://example.invalid/other", R2DBC_USERNAME, "other", R2DBC_PASSWORD, "other");

    private static Stream<String> unsafeCloudUrls() {
        return Stream.of(
                "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test_extra?sslMode=REQUIRED",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED",
                "jdbc:mysql://db.example:3307/melonhub_rbac_test?sslMode=REQUIRED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=DISABLED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sessionVariables=x",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sslMode=DISABLED",
                "jdbc:mysql://db.example:3306/melonhub_rbac_test");
    }

    @DisplayName("R30 云端测试守卫仅放行专用测试库且强制 TLS")
    @Test void acceptsOnlyDedicatedCloudSchemaWithTls() {
        assertThatCode(() -> CloudTestDatabaseGuard.validate(CLOUD_URL, CLOUD_HOST, CLOUD_PORT)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @DisplayName("R30 云端测试守卫连接前拦截非测试库、错端口或禁用 TLS 地址")
    @MethodSource("unsafeCloudUrls")
    void rejectsUnsafeTargetsBeforeConnecting(String url) {
        assertThatThrownBy(() -> CloudTestDatabaseGuard.validate(url, CLOUD_HOST, CLOUD_PORT)).isInstanceOf(IllegalStateException.class);
    }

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
