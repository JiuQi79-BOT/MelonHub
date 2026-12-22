package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R30_LocalProfileRejectsWrongDatabasePortOrUnsafeOptionsUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @ParameterizedTest
    @DisplayName("R30 local 配置拦截错库名、错端口或禁用 TLS 参数")
    @MethodSource("unsafeLocalUrls")
    void localProfileRejectsWrongDatabasePortOrUnsafeOptions(String url) {
        assertThatThrownBy(() -> validate(local().withProperty(JDBC_URL, url))).isInstanceOf(IllegalStateException.class);
    }
}
