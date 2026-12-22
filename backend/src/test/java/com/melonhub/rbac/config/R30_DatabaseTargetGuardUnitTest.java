package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

/**
 * 对应需求：R30（见 doc/requirements.md）。
 * 因需调用包级可见的 {@link CloudDatabaseConfiguration#databaseTargetGuard(org.springframework.core.env.Environment)}，本类保留在 {@code config} 同包下。
 */
class R30_DatabaseTargetGuardUnitTest {
    private static final String LOCAL_PROFILE = "local", CLOUD_PROFILE = "cloud", TEST_PROFILE = "test";
    private static final String INVALID_TARGET = "automatic", TARGET = "TEST_DB_TARGET";
    private static final String LOCAL_HOST_PROPERTY = "LOCAL_DB_HOST", CLOUD_HOST_PROPERTY = "CLOUD_DB_HOST";
    private static final String JDBC_URL = "spring.datasource.url", CLOUD_HOST = "db.example", SWARM_HOST = "lab_mysql";
    private static final String LOCAL_URL = "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED";
    private static final String CLOUD_URL = "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED";
    private static final String SWARM_URL = "jdbc:mysql://lab_mysql:3306/melonhub_rbac?sslMode=REQUIRED";
    private static final String TEST_URL = "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED";
    private static final Map<String, String> LOCAL_FIXTURE = Map.of(
            LOCAL_HOST_PROPERTY, "127.0.0.1", "LOCAL_DB_PORT", "3306", JDBC_URL, LOCAL_URL,
            "spring.datasource.username", "root", "spring.datasource.password", "test-only-placeholder");

    private static Stream<String> unsafeLocalUrls() {
        return Stream.of("jdbc:mysql://127.0.0.1:3306/other_project?sslMode=REQUIRED", TEST_URL,
                "jdbc:mysql://127.0.0.1:3307/melonhub_rbac?sslMode=REQUIRED",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=DISABLED",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED&sessionVariables=x",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED&sslMode=DISABLED");
    }

    private MockEnvironment local() {
        MockEnvironment env = new MockEnvironment();
        LOCAL_FIXTURE.forEach(env::setProperty);
        env.setActiveProfiles(LOCAL_PROFILE);
        return env;
    }

    private void validate(MockEnvironment env) {
        CloudDatabaseConfiguration.databaseTargetGuard(env).postProcessBeanFactory(new DefaultListableBeanFactory());
    }

    @DisplayName("R30 local 配置使用本机凭据不依赖云端配置")
    @Test void localProfileUsesItsOwnCredentialsWithoutCloudConfiguration() {
        assertThatCode(() -> validate(local())).doesNotThrowAnyException();
    }

    @DisplayName("R30 cloud 配置强制匹配指定数据库端点")
    @Test void cloudProfileStillRequiresItsConfiguredEndpoint() {
        MockEnvironment env = local().withProperty(CLOUD_HOST_PROPERTY, CLOUD_HOST).withProperty(JDBC_URL, CLOUD_URL);
        env.setActiveProfiles(CLOUD_PROFILE);
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
        env.setProperty(JDBC_URL, LOCAL_URL);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("R30 cloud 配置兼容 Swarm 含下划线服务名（如 lab_mysql）")
    @Test void cloudProfileAcceptsSwarmServiceNamesWithUnderscores() {
        MockEnvironment env = local().withProperty(CLOUD_HOST_PROPERTY, SWARM_HOST).withProperty(JDBC_URL, SWARM_URL);
        env.setActiveProfiles(CLOUD_PROFILE);
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
    }

    @DisplayName("R30 local 配置禁止指向非回环远程主机")
    @Test void localProfileCannotBeRedirectedToARemoteHost() {
        MockEnvironment env = local().withProperty(LOCAL_HOST_PROPERTY, CLOUD_HOST).withProperty(JDBC_URL, CLOUD_URL);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @DisplayName("R30 local 配置拦截错库名、错端口或禁用 TLS 参数")
    @MethodSource("unsafeLocalUrls")
    void localProfileRejectsWrongDatabasePortOrUnsafeOptions(String url) {
        assertThatThrownBy(() -> validate(local().withProperty(JDBC_URL, url))).isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("R30 禁止同时激活冲突的 cloud 与 local Profile")
    @Test void rejectsAmbiguousProfiles() {
        MockEnvironment env = local();
        env.setActiveProfiles(CLOUD_PROFILE, LOCAL_PROFILE);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }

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
