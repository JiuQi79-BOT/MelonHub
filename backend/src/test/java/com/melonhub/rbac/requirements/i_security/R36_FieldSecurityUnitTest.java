package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import java.util.Map;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R36 字段加密和记录签名的纯单元测试。 */
class R36_FieldSecurityUnitTest {

    private static final int[] AES_VALID = {16, 24, 32};
    private static final int[] AES_INVALID = {0, 15, 17, 23, 25, 31, 33};
    private static final int HMAC_MIN = 32;
    private static final String KEY = "k".repeat(HMAC_MIN);
    private static final String[] FIELDS = {"", "A", "张三", "☎+86 000-1234", "姓名".repeat(50), "𠮷野"};
    private static final String[] BAD_ENVELOPES = {"", "!", "AAAA", "A".repeat(16), "A".repeat(36)};
    private static final String[] BAD_SIGNATURES = {null, "", " ", "x", "00", "g".repeat(64)};
    private static final String TABLE = "users", OTHER_TABLE = "roles";
    private static final long ID = 1L, OTHER_ID = 2L;
    private static final int VERSION = 3;
    private static final Map<String, Object> ROW = Map.of("id", ID, "name", "Alice", "enabled", true);
    private static final List<Map<String,Object>> CHANGES = List.of(
            Map.of("id", OTHER_ID, "name", "Alice", "enabled", true),
            Map.of("id", ID, "name", "Bob", "enabled", true),
            Map.of("id", ID, "name", "Alice", "enabled", false),
            Map.of("id", ID, "name", "Alice"),
            Map.of("id", ID, "name", "Alice", "enabled", true, "phone", ""));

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

    @Test
    @DisplayName("R36 签名校验接受重排字段，拒绝表、主键、版本和单个字段的更改")
    void recordSignerBindsRecordFieldsAndVersion() {
        RecordSigner signer = new RecordSigner(KEY);
        String signature = signer.sign(TABLE, ID, VERSION, ROW);
        assertThat(signer.verify(TABLE, ID, VERSION, new TreeMap<>(ROW), signature)).isTrue();
        assertThat(signer.verify(OTHER_TABLE, ID, VERSION, ROW, signature)).isFalse();
        assertThat(signer.verify(TABLE, OTHER_ID, VERSION, ROW, signature)).isFalse();
        assertThat(signer.verify(TABLE, ID, VERSION + 1, ROW, signature)).isFalse();
        for (var changed : CHANGES) assertThat(signer.verify(TABLE, ID, VERSION, changed, signature)).isFalse();
        for (String input : BAD_SIGNATURES) assertThat(signer.verify(TABLE, ID, VERSION, ROW, input)).isFalse();
    }
}
