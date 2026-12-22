package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class CardinalityLowerAndUpperBoundsCoverBothRelationshipsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void cardinalityLowerAndUpperBoundsCoverBothRelationships() throws Exception {
        long first = role(Set.of(loginOne), Set.of());
        long other = role(Set.of(loginTwo), Set.of());
        constraint("USER_ROLE","CARDINALITY",Map.of("minimum",1,"maximum",1));
        send(put(grantPath(first)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(other)), Map.of()).andExpect(status().isConflict());
        send(delete(grantPath(first)), null).andExpect(status().isConflict());
        constraint("ROLE_PERMISSION","CARDINALITY",Map.of("minimum",1,"maximum",1));
        role(Set.of(pageOne), Set.of());
        send(post(AUTHORIZATION + "/roles"), new RoleInput("too-many-"+suffix,"上限","",true,Set.of(),Set.of(loginOne,loginTwo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CARDINALITY"));
        send(post(AUTHORIZATION + "/roles"), new RoleInput("too-few-"+suffix,"下限","",true,Set.of(),Set.of()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_CARDINALITY"));
    }
}
