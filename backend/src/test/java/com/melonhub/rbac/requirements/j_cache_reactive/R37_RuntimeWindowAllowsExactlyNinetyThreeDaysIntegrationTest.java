package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;

/** R37 独立用例。 */
class R37_RuntimeWindowAllowsExactlyNinetyThreeDaysIntegrationTest extends R37_LogHttpIntegrationFixture {
    @Test
    void runtimeWindowAllowsExactlyNinetyThreeDays() throws Exception {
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
