package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** R30 独立用例。 */
class R30_CloudProfileAcceptsSwarmServiceNamesWithUnderscoresUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 cloud 配置兼容 Swarm 含下划线服务名（如 lab_mysql）")
    @Test
    void cloudProfileAcceptsSwarmServiceNamesWithUnderscores() {
        MockEnvironment env = local().withProperty("CLOUD_DB_HOST", "lab_mysql")
                .withProperty("spring.datasource.url", "jdbc:mysql://lab_mysql:3306/melonhub_rbac?sslMode=REQUIRED");
        env.setActiveProfiles("cloud");
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
    }
}
