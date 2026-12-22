package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R30_RejectsUnsafeTargetsBeforeConnectingUnitTest extends R30_CloudTestDatabaseGuardUnitFixture {
    @ParameterizedTest
    @DisplayName("R30 云端测试守卫连接前拦截非测试库、错端口或禁用 TLS 地址")
    @MethodSource("unsafeCloudUrls")
    void rejectsUnsafeTargetsBeforeConnecting(String url) {
        assertThatThrownBy(() -> CloudTestDatabaseGuard.validate(url, CLOUD_HOST, CLOUD_PORT)).isInstanceOf(IllegalStateException.class);
    }
}
