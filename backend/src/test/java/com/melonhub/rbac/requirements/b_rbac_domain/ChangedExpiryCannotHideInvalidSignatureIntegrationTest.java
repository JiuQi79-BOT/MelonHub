package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class ChangedExpiryCannotHideInvalidSignatureIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void changedExpiryCannotHideInvalidSignature() throws Exception {
        long role = role(Set.of(loginOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        db.update("update global_role_grants set expires_at=current_timestamp-interval 1 day where user_id=?", user);
        persistence.clear();
        send(get(effectivePath(a1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }
}
