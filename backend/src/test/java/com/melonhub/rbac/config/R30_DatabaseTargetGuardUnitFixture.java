package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;
import java.util.stream.Stream;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

/**
 * 对应需求：R30（见 doc/requirements.md）。
 * 因需调用包级可见的 {@link CloudDatabaseConfiguration#databaseTargetGuard(org.springframework.core.env.Environment)}，本类保留在 {@code config} 同包下。
 */
abstract class R30_DatabaseTargetGuardUnitFixture {
    protected static final String LOCAL_PROFILE = "local", CLOUD_PROFILE = "cloud", TEST_PROFILE = "test";
    protected static final String INVALID_TARGET = "automatic", TARGET = "TEST_DB_TARGET";
    protected static final String LOCAL_HOST_PROPERTY = "LOCAL_DB_HOST", CLOUD_HOST_PROPERTY = "CLOUD_DB_HOST";
    protected static final String JDBC_URL = "spring.datasource.url", CLOUD_HOST = "db.example", SWARM_HOST = "lab_mysql";
    protected static final String LOCAL_URL = "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED";
    protected static final String CLOUD_URL = "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED";
    protected static final String SWARM_URL = "jdbc:mysql://lab_mysql:3306/melonhub_rbac?sslMode=REQUIRED";
    protected static final String TEST_URL = "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED";
    protected static final Map<String, String> LOCAL_FIXTURE = Map.of(
            LOCAL_HOST_PROPERTY, "127.0.0.1", "LOCAL_DB_PORT", "3306", JDBC_URL, LOCAL_URL,
            "spring.datasource.username", "root", "spring.datasource.password", "test-only-placeholder");

    protected static Stream<String> unsafeLocalUrls() {
        return Stream.of("jdbc:mysql://127.0.0.1:3306/other_project?sslMode=REQUIRED", TEST_URL,
                "jdbc:mysql://127.0.0.1:3307/melonhub_rbac?sslMode=REQUIRED",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=DISABLED",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED&sessionVariables=x",
                "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED&sslMode=DISABLED");
    }

    protected MockEnvironment local() {
        MockEnvironment env = new MockEnvironment();
        LOCAL_FIXTURE.forEach(env::setProperty);
        env.setActiveProfiles(LOCAL_PROFILE);
        return env;
    }

    protected void validate(MockEnvironment env) {
        CloudDatabaseConfiguration.databaseTargetGuard(env).postProcessBeanFactory(new DefaultListableBeanFactory());
    }

}
