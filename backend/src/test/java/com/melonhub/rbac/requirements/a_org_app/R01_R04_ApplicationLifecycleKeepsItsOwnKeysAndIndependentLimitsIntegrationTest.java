package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_ApplicationLifecycleKeepsItsOwnKeysAndIndependentLimitsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @Test
    void applicationLifecycleKeepsItsOwnKeysAndIndependentLimits() throws Exception {
        r.updateApplication(a2, new Requests.Application("New App", "updated-" + a2, "changed", "Owner"), "test");
        for (Integer limit : java.util.Arrays.asList(1, 0, null)) {
            r.applicationRateLimit(a2, limit, "test");
            assertThat(r.applications(List.of(a2))).singleElement().satisfies(row -> {
                assertThat(row).containsEntry("name", "New App").containsEntry("code", "updated-" + a2);
                assertThat(row.get("rateLimit")).isEqualTo(limit);
            });
        }
        r.applicationStatus(a2, false, "test");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key2)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key1)).andExpect(status().isOk());
        r.applicationStatus(a2, true, "test");
        mvc.perform(get("/api/v1/departments").header("X-API-Key", key2)).andExpect(status().isOk());
        r.deleteApplication(a2, "test");
        assertThat(r.applications(List.of(a2))).isEmpty();
    }
}
