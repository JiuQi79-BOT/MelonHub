package com.melonhub.rbac.config;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R30 独立用例。 */
class R30_LocalProfileUsesItsOwnCredentialsWithoutCloudConfigurationUnitTest extends R30_DatabaseTargetGuardUnitFixture {
    @DisplayName("R30 local 配置使用本机凭据不依赖云端配置")
    @Test
    void localProfileUsesItsOwnCredentialsWithoutCloudConfiguration() {
        assertThatCode(() -> validate(local())).doesNotThrowAnyException();
    }
}
