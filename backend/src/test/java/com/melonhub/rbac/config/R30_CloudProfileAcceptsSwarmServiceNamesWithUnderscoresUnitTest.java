package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class R30_CloudProfileAcceptsSwarmServiceNamesWithUnderscoresUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 cloud 配置兼容 Swarm 含下划线服务名（如 lab_mysql）")
    @Test void cloudProfileAcceptsSwarmServiceNamesWithUnderscores() {
        MockEnvironment env = local().withProperty(CLOUD_HOST_PROPERTY, SWARM_HOST).withProperty(JDBC_URL, SWARM_URL);
        env.setActiveProfiles(CLOUD_PROFILE);
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
    }
}
