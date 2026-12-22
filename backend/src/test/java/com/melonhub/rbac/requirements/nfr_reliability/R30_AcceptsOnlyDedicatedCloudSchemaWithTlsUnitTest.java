package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.*;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R30 独立用例。 */
class R30_AcceptsOnlyDedicatedCloudSchemaWithTlsUnitTest extends R30_CloudTestDatabaseGuardUnitFixture {
    @DisplayName("R30 云端测试守卫仅放行专用测试库且强制 TLS")
    @Test
    void acceptsOnlyDedicatedCloudSchemaWithTls() {
        assertThatCode(() -> CloudTestDatabaseGuard.validate("jdbc:mysql://db.example:3306/melonhub_rbac_test?sslMode=REQUIRED", "db.example", "3306")).doesNotThrowAnyException();
    }
}
