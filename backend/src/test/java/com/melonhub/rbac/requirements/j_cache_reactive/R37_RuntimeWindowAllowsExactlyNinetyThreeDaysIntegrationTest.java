package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class R37_RuntimeWindowAllowsExactlyNinetyThreeDaysIntegrationTest extends R37_LogHttpIntegrationFixture {
    @Test void runtimeWindowAllowsExactlyNinetyThreeDays() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        for (Window row : WINDOWS) {
            var request = get(PATH).header("Authorization", token).param("to", row.to());
            if (row.from() != null) request.param("from", row.from());
            assertThat(mvc.perform(request).andReturn().getResponse().getStatus())
                    .as(row.toString()).isEqualTo(row.status());
        }
    }
}
