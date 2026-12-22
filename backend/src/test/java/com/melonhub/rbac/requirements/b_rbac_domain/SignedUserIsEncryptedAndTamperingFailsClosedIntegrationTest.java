package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class SignedUserIsEncryptedAndTamperingFailsClosedIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void signedUserIsEncryptedAndTamperingFailsClosed() throws Exception {
        String value = db.queryForObject("select name from users where id=?", String.class, user);
        org.assertj.core.api.Assertions.assertThat(value != null && value.startsWith("enc:")).isTrue();
        db.update("update users set email='changed' where id=?", user);
        persistence.clear();
        send(get("/api/admin/users"), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }
}
