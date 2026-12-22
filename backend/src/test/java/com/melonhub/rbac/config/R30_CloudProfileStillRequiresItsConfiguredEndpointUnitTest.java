package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class R30_CloudProfileStillRequiresItsConfiguredEndpointUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 cloud 配置强制匹配指定数据库端点")
    @Test void cloudProfileStillRequiresItsConfiguredEndpoint() {
        MockEnvironment env = local().withProperty(CLOUD_HOST_PROPERTY, CLOUD_HOST).withProperty(JDBC_URL, CLOUD_URL);
        env.setActiveProfiles(CLOUD_PROFILE);
        assertThatCode(() -> validate(env)).doesNotThrowAnyException();
        env.setProperty(JDBC_URL, LOCAL_URL);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
