package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** R30 独立用例。 */
class R30_LocalProfileCannotBeRedirectedToARemoteHostUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 local 配置禁止指向非回环远程主机")
    @Test
    void localProfileCannotBeRedirectedToARemoteHost() {
        MockEnvironment env = local().withProperty("LOCAL_DB_HOST", "db.example")
                .withProperty("spring.datasource.url", "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED");
        assertThatThrownBy(() -> validate(env)).isInstanceOf(IllegalStateException.class);
    }
}
