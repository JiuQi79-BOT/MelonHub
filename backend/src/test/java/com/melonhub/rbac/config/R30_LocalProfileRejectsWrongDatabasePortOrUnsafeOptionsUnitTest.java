package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** R30 独立用例。 */
class R30_LocalProfileRejectsWrongDatabasePortOrUnsafeOptionsUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @ParameterizedTest
    @DisplayName("R30 local 配置拦截错库名、错端口或禁用 TLS 参数")
    @ValueSource(strings = {
        "jdbc:mysql://127.0.0.1:3306/other_project?sslMode=REQUIRED",
        "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED",
        "jdbc:mysql://127.0.0.1:3307/melonhub_rbac?sslMode=REQUIRED",
        "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=DISABLED",
        "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED&sessionVariables=x",
        "jdbc:mysql://127.0.0.1:3306/melonhub_rbac?sslMode=REQUIRED&sslMode=DISABLED"
    })
    void localProfileRejectsWrongDatabasePortOrUnsafeOptions(String url) {
        assertThatThrownBy(() -> validate(local().withProperty("spring.datasource.url", url))).isInstanceOf(IllegalStateException.class);
    }
}
