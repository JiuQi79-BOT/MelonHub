package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class R37_RequestIdActorAndPaginationRespectBothBoundsIntegrationTest extends R37_LogHttpIntegrationFixture {
    @Test void requestIdActorAndPaginationRespectBothBounds() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        for (Input row : FILTERS) {
            var request = get(PATH).header("Authorization", token);
            if (row.requestId() != null) request.param("requestId", row.requestId());
            if (row.actor() != null) request.param("actorId", row.actor());
            if (row.page() != null) request.param("page", row.page());
            if (row.size() != null) request.param("size", row.size());
            var response = mvc.perform(request).andReturn().getResponse();
            assertThat(response.getStatus()).as(row.toString()).isEqualTo(row.status());
            if (row.status() == ACCEPT) {
                assertThat(mapper.readTree(response.getContentAsByteArray()).path("items").isArray()).isTrue();
            }
        }
    }
}
