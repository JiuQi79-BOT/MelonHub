package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;

class R37_LogHttpIntegrationTest extends SecurityIntegrationSupport {
    private static final String PATH = "/api/admin/audit/runtime";

    @Test void requestIdActorAndPaginationRespectBothBounds() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header("Authorization",token).param("requestId","r".repeat(128))
                .param("actorId","1").param("page","20").param("size","500"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        for (String[] pair : new String[][]{{"requestId","r".repeat(129)},{"requestId","a b"},{"actorId","0"},
                {"page","0"},{"size","0"},{"size","501"}}) {
            mvc.perform(get(PATH).header("Authorization",token).param(pair[0],pair[1])).andExpect(status().isBadRequest());
        }
        mvc.perform(get(PATH).header("Authorization",token).param("page","21").param("size","500"))
                .andExpect(status().isBadRequest());
    }

    @Test void runtimeWindowAllowsExactlyNinetyThreeDays() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        java.time.Instant start = java.time.Instant.parse("2026-01-01T00:00:00Z");
        java.time.Instant end = start.plus(java.time.Duration.ofDays(93));
        mvc.perform(get(PATH).header("Authorization",token).param("from",start.toString()).param("to",end.toString()))
                .andExpect(status().isOk());
        for (java.time.Instant outside : java.util.List.of(start,end.plusSeconds(1))) {
            mvc.perform(get(PATH).header("Authorization",token).param("from",start.toString()).param("to",outside.toString()))
                    .andExpect(status().isBadRequest());
        }
    }
}
