package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.integrity.RecordProtection;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R36 独立用例。 */
class R36_RejectsInvalidVersionsAndMalformedEnvelopesIntegrationTest extends R36_MigrationIntegrationFixture {
    @Test
    void rejectsInvalidVersionsAndMalformedEnvelopes() {
        assertThatThrownBy(() -> keys(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> keys(2, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> keys(2, 2)).isInstanceOf(IllegalArgumentException.class);
        RecordProtection active = keys(2, 0);
        for (String text : List.of("plain", "other:1:f", "enc:1:x", "enc:no:x", "enc:2:!")) {
            assertThatThrownBy(() -> active.decrypt(text)).isInstanceOf(ApiException.class);
        }
        for (String text : List.of("1", "0:unknown", "x:bad", "2:bad")) {
            assertThatThrownBy(() -> active.verify(text, "users", 1)).isInstanceOf(ApiException.class);
        }
    }
}
