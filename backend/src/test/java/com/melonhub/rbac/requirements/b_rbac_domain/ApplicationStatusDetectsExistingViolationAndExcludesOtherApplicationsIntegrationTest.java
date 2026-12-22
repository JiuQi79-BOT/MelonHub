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
class ApplicationStatusDetectsExistingViolationAndExcludesOtherApplicationsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void applicationStatusDetectsExistingViolationAndExcludesOtherApplications() throws Exception {
        long assignment = role(Set.of(loginOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        constraint("USER_ROLE","CARDINALITY",Map.of("applicationId",a1,"maximum",0));
        send(get(AUTHORIZATION + "/constraints/status").param("applicationId", Long.toString(a1)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations[0].code").value("CONSTRAINT_CARDINALITY"));
        send(get(AUTHORIZATION + "/constraints/status").param("applicationId", Long.toString(a2)), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.violations").isEmpty());
    }
}
