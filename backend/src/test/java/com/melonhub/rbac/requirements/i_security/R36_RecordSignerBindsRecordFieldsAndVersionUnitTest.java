package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.infrastructure.security.integrity.RecordSigner;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R36_RecordSignerBindsRecordFieldsAndVersionUnitTest extends R36_FieldSecurityUnitFixture {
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
