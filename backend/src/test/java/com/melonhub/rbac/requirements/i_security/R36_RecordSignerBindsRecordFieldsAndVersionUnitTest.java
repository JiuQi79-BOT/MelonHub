package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R36 独立用例。 */
class R36_RecordSignerBindsRecordFieldsAndVersionUnitTest extends R36_FieldSecurityUnitFixture {
    @Test
    @DisplayName("R36 HMAC 签名绑定版本和全部记录字段")
    void recordSignerBindsRecordFieldsAndVersion() {
        RecordSigner signer = new RecordSigner("01234567890123456789012345678901");
        Map<String, Object> record = Map.of("id", 1L, "name", "Alice", "enabled", true);

        String signature = signer.sign("users", 1L, 3, record);

        assertThat(signer.verify("users", 1L, 3, record, signature)).isTrue();
        assertThat(signer.verify("users", 1L, 4, record, signature)).isFalse();
        assertThat(signer.verify("users", 1L, 3, Map.of("id", 1L, "name", "Bob", "enabled", true), signature))
                .isFalse();
    }
}
