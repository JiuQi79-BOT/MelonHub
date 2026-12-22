package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GlobalGrantChangesQueueUserEventsOnlyForAffectedApplicationsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void globalGrantChangesQueueUserEventsOnlyForAffectedApplications() throws Exception {
        long unrelated = ((Number) r.application(new Requests.Application(OTHER_APP_NAME, OTHER_APP_PREFIX + suffix, EMPTY_TEXT), ACTOR)
                .get("id")).longValue();
        long parent = role(Set.of(loginTwo), Set.of());
        long child = role(Set.of(buttonOne), Set.of(parent));
        long firstHook = roleChangeHook(a1);
        long secondHook = roleChangeHook(a2);
        long unrelatedHook = roleChangeHook(unrelated);
        String externalId = GLOBAL_USER_PREFIX + suffix;

        send(put(grantPath(child)), Map.of()).andExpect(status().isOk());
        send(delete(grantPath(child)), null).andExpect(status().isNoContent());
        String roleCode = db.queryForObject("SELECT code FROM global_roles WHERE id=?", String.class, child);
        Map<String, List<Map<String, String>>> batch = Map.of("grants", List.of(Map.of("externalId", externalId, "roleCode", roleCode)));
        send(post(ROLE_GRANT_IMPORT), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1));
        send(post(ROLE_GRANT_IMPORT), batch).andExpect(status().isOk())
                .andExpect(jsonPath("$.unchanged").value(1));

        assertUserEvents(firstHook, a1, child, externalId);
        assertUserEvents(secondHook, a2, child, externalId);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM webhook_deliveries WHERE webhook_id=?", Long.class, unrelatedHook))
                .isZero();
    }
}
