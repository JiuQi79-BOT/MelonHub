package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** R30 独立用例。 */
class R30_CloudProfileStillRequiresItsConfiguredEndpointUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 cloud 配置强制匹配指定数据库端点")
    @Test
    void cloudProfileStillRequiresItsConfiguredEndpoint() {
        MockEnvironment env = local().withProperty("CLOUD_DB_HOST", "db.example")
                .withProperty("spring.datasource.url", "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED");
        env.setActiveProfiles("cloud");
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
        env.setProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED");
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
