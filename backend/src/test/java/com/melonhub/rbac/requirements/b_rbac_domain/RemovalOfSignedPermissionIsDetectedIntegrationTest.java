package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class RemovalOfSignedPermissionIsDetectedIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void removalOfSignedPermissionIsDetected() throws Exception {
        long id = role(Set.of(loginOne, buttonOne), Set.of());
        send(put(grantPath(id)), Map.of()).andExpect(status().isOk());
        db.update("delete from global_role_permissions where role_id=? and permission_id=?", id, buttonOne);
        persistence.clear();
        send(get(effectivePath(a1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }
}
