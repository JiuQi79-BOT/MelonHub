package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R36_FieldCipherRoundTripsWithRandomIvUnitTest extends R36_FieldSecurityUnitFixture {
    @Test
    @DisplayName("R36 AES 三种密钥长度均能回读空值、中文、电话和补充字符，每次 IV 互异")
    void fieldCipherRoundTripsWithRandomIv() {
        for (int length : AES_VALID) {
            FieldCipher cipher = new FieldCipher(KEY.substring(0, length));
            for (String text : FIELDS) {
                String first = cipher.encrypt(text);
                String second = cipher.encrypt(text);
                assertThat(first).isNotEqualTo(second);
                assertThat(cipher.decrypt(first)).isEqualTo(text);
                assertThat(cipher.decrypt(second)).isEqualTo(text);
            }
        }
    }
}
