package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;

class R35_ExclusionRejectsEitherOrderIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false,true})
    void exclusionRejectsEitherOrderAndSimultaneousGrant(boolean reverse) throws Exception {
        long left = role(Set.of(loginOne),Set.of());
        long right = role(Set.of(loginTwo),Set.of());
        constraint(USER_ROLE_SCOPE,MUTUAL_EXCLUSION,Map.of("leftRoleId",left,"rightRoleId",right));
        send(put(grantsPath()),Map.of("roleIds",List.of(left,right)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(MUTUAL_EXCLUSION_CONFLICT));
        send(put(grantPath(reverse ? right : left)),Map.of()).andExpect(status().isOk());
        send(put(grantPath(reverse ? left : right)),Map.of()).andExpect(status().isConflict());
    }
}
