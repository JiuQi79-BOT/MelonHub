package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.infrastructure.security.crypto.FieldCipher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R36 独立用例。 */
class R36_FieldCipherRoundTripsWithRandomIvUnitTest extends R36_FieldSecurityUnitFixture {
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
}
