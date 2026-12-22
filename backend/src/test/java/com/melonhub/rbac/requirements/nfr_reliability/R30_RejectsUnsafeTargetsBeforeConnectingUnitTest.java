package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** R30 独立用例。 */
class R30_RejectsUnsafeTargetsBeforeConnectingUnitTest extends R30_CloudTestDatabaseGuardUnitFixture {
    @ParameterizedTest
    @DisplayName("R30 云端测试守卫连接前拦截非测试库、错端口或禁用 TLS 地址")
    @ValueSource(strings = {
        "jdbc:mysql://db.example:3306/melonhub_rbac?sslMode=REQUIRED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test_extra?sslMode=REQUIRED",
        "jdbc:mysql://127.0.0.1:3306/melonhub_rbac_test?sslMode=REQUIRED",
        "jdbc:mysql://db.example:3307/melonhub_rbac_test?sslMode=REQUIRED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=DISABLED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sessionVariables=x",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED&sslMode=DISABLED",
        "jdbc:mysql://db.example:3306/melonhub_rbac_test"
    })
    void rejectsUnsafeTargetsBeforeConnecting(String url) {
        assertThatThrownBy(() -> CloudTestDatabaseGuard.validate(url, "db.example", "3306")).isInstanceOf(IllegalStateException.class);
    }
}
