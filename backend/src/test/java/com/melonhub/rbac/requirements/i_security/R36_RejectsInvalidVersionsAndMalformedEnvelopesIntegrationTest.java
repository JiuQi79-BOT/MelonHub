package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.integrity.RecordProtection;
import org.junit.jupiter.api.Test;

class R36_RejectsInvalidVersionsAndMalformedEnvelopesIntegrationTest extends R36_MigrationIntegrationFixture {
    @Test
    void rejectsInvalidVersionsAndMalformedEnvelopes() {
        for (VersionPair pair : INVALID_VERSIONS) {
            assertThatThrownBy(() -> keys(pair.current(), pair.previous())).isInstanceOf(IllegalArgumentException.class);
        }
        RecordProtection active = keys(ROTATED_VERSION, NO_PREVIOUS_VERSION);
        for (String text : INVALID_ENVELOPES) {
            assertThatThrownBy(() -> active.decrypt(text)).isInstanceOf(ApiException.class);
        }
        for (String text : INVALID_SIGNATURES) {
            assertThatThrownBy(() -> active.verify(text, USERS_TABLE, FIRST_ROW_ID)).isInstanceOf(ApiException.class);
        }
    }
}
