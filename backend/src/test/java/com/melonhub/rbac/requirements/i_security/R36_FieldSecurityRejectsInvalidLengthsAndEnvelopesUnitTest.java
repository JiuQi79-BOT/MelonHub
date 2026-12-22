package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import org.junit.jupiter.api.Test;

class R36_FieldSecurityRejectsInvalidLengthsAndEnvelopesUnitTest extends R36_FieldSecurityUnitFixture {
    @Test void fieldSecurityRejectsInvalidLengthsAndEnvelopes() {
        for (int length : AES_INVALID) {
            assertThatIllegalArgumentException().isThrownBy(() -> new FieldCipher("k".repeat(length)));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> new RecordSigner(KEY.substring(1)));
        assertThatCode(() -> new RecordSigner(KEY + "k")).doesNotThrowAnyException();
        FieldCipher cipher = new FieldCipher(KEY);
        for (String input : BAD_ENVELOPES) {
            assertThatIllegalArgumentException().isThrownBy(() -> cipher.decrypt(input));
        }
    }
}
