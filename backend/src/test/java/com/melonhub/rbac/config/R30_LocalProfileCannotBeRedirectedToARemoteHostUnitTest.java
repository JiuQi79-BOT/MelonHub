package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class R30_LocalProfileCannotBeRedirectedToARemoteHostUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 local 配置禁止指向非回环远程主机")
    @Test void localProfileCannotBeRedirectedToARemoteHost() {
        MockEnvironment env = local().withProperty(LOCAL_HOST_PROPERTY, CLOUD_HOST).withProperty(JDBC_URL, CLOUD_URL);
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
