package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_UsersArePagedAndSearchableIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R2 用户列表支持分页、关键词及筛选检索")
    @Test
    void usersArePagedAndSearchable() {
        Map<String, Object> page = r.users(external, null, null, null, 1, 1);
        assertThat(page.get("total")).isEqualTo(2L);
        assertThat((List<?>) page.get("items")).hasSize(1);
        assertThat(((Map<?, ?>) ((List<?>) page.get("items")).get(0)).get("departmentIds")).isEqualTo(List.of(d1, d2));
        assertThat(r.users(external, d2, null, null, 1, 20).get("total")).isEqualTo(1L);
        assertThat(r.users("%", null, null, null, 1, 20).get("total")).isEqualTo(0L);
    }
}
