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
class OneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestorsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void oneGrantCanAuthorizeTwoApplicationsAndContributesOnlySelectedNodesAndTheirAncestors() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());

        send(put(grantPath(role)), java.util.Map.of()).andExpect(status().isOk())
                .andExpect(jsonPath("$.grantId").isNotEmpty());
        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(true))
                .andExpect(jsonPath("$.direct[0].code").value("orders:approve"))
                .andExpect(jsonPath("$.inherited[0].code").value("login"))
                .andExpect(jsonPath("$.inherited[1].code").value("orders"));
        send(get(effectivePath(a2)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(true))
                .andExpect(jsonPath("$.direct.length()").value(1))
                .andExpect(jsonPath("$.direct[0].code").value("login"))
                .andExpect(jsonPath("$.inherited").isEmpty());

        send(delete(grantPath(role)), null).andExpect(status().isNoContent());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
    }
}
