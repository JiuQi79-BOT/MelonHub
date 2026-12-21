package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R36 字段加密和记录签名的纯单元测试。 */
class R36_FieldSecurityUnitTest {

    @Test
    @DisplayName("R36 AES 字段加密每次使用随机 IV，且可以还原明文")
    void fieldCipherRoundTripsWithRandomIv() {
        FieldCipher cipher = new FieldCipher("01234567890123456789012345678901");

        String first = cipher.encrypt("张三");
        String second = cipher.encrypt("张三");

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo("张三");
        assertThat(cipher.decrypt(second)).isEqualTo("张三");
    }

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
