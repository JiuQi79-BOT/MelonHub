package com.melonhub.rbac.requirements.nfr_reliability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R29 独立用例。 */
class R29_HealthReportsDatabaseAndCacheIntegrationTest extends R29_GlobalRateLimiterAndHealthIntegrationFixture {
    @DisplayName("R29 健康检查接口准确回报数据库与缓存状态")
    @Test
    void healthReportsDatabaseAndCache() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP")).andExpect(jsonPath("$.cache").exists()).andExpect(jsonPath("$.model").value("RBAC2"));
    }
}
