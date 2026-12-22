package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

/**
 * 对应需求：R30（见 doc/requirements.md）。
 * 因需调用包级可见的 {@link CloudDatabaseConfiguration#databaseTargetGuard(org.springframework.core.env.Environment)}，本类保留在 {@code config} 同包下。
 */
abstract class R30_DatabaseTargetGuardUnitFixture {
    MockEnvironment local() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("LOCAL_DB_HOST", "127.0.0.1")
                .withProperty("LOCAL_DB_PORT", "3306")
                .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED")
                .withProperty("spring.datasource.username", "root")
                .withProperty("spring.datasource.password", "test-only-placeholder");
        env.setActiveProfiles("local");
        return env;
    }

    void validate(MockEnvironment env) {
        CloudDatabaseConfiguration.databaseTargetGuard(env).postProcessBeanFactory(new DefaultListableBeanFactory());
    }

}
