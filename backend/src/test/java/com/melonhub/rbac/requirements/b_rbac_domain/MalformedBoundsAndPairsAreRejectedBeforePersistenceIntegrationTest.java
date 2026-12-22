package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class MalformedBoundsAndPairsAreRejectedBeforePersistenceIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void malformedBoundsAndPairsAreRejectedBeforePersistence() throws Exception {
        String route = AUTHORIZATION + "/constraints";
        for (Map<String, Object> params : List.<Map<String, Object>>of(Map.of(), Map.of("minimum", -1),
                Map.of("maximum", 2147483648L), Map.of("maximum", "4"), Map.of("minimum", 1.25),
                Map.of("maximum", 2, "kind", "LOCAL"), Map.of("maximum", 2, "kind", "DOMAIN"),
                Map.of("maximum", 2, "departmentId", 1), Map.of("maximum", 2, "applicationId", 0),
                Map.of("maximum", 2, "userId", "3"), Map.of("maximum", 2, "roleId", 1.5))) {
            send(post(route), Map.of("scope","USER_ROLE", "type","CARDINALITY", "params",params, "enabled",true))
                    .andExpect(status().isBadRequest());
        }
        for (boolean exclusion : List.of(true, false)) {
            String type = exclusion ? "MUTUAL_EXCLUSION" : "CO_OCCURRENCE";
            String a = exclusion ? "leftPermissionId" : "requiredPermissionId";
            String b = exclusion ? "rightPermissionId" : "companionPermissionId";
            for (Map<String, Object> params : List.<Map<String, Object>>of(Map.of(a, loginOne), Map.of(b, loginTwo),
                    Map.of(a, loginOne, b, "2"), Map.of(a, -1, b, loginTwo), Map.of(a, 1, b, 1))) {
                send(post(route), Map.of("scope","ROLE_PERMISSION", "type",type, "params",params, "enabled",true))
                        .andExpect(status().isBadRequest());
            }
            constraint("ROLE_PERMISSION", type, Map.of(a, 2147483648L, b, 2147483649L));
        }
        send(get(route), null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }
}
