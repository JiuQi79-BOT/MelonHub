package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R18 独立用例。 */
class R18_ApplicationScopeBelongsToTheAccountNotTheRoleIntegrationTest extends R18_AdminRoleIntegrationFixture {
    @DisplayName("R19 软件管理范围属于账号而非管理员角色")
    @Test
    void applicationScopeBelongsToTheAccountNotTheRole() throws Exception {
        long dept = r.department(new Requests.Department("Scope", "scope-" + suffix), null, "test");
        long a1 = ((Number) r.application(new Requests.Application("ScopeOne", "sa1-" + suffix, ""), "test").get("id")).longValue();
        long a2 = ((Number) r.application(new Requests.Application("ScopeTwo", "sa2-" + suffix, ""), "test").get("id")).longValue();
        String limited = login(account("limited", "ADMIN", List.of(a1)));
        as(limited, get("/api/auth/me"), null).andExpect(jsonPath("$.allApplications").value(false)).andExpect(jsonPath("$.applicationIds[0]").value(a1));
        as(limited, get("/api/admin/authorization/applications/" + a1 + "/permissions"), null).andExpect(status().isOk());
        as(limited, get("/api/admin/authorization/applications/" + a2 + "/permissions"), null).andExpect(status().isForbidden());
        as(limited, get("/api/admin/applications"), null).andExpect(jsonPath("$.length()").value(1));
        // A platform function stays platform-wide: the limit only applies to per-application operations.
        as(limited, post("/api/admin/departments"), Map.of("name", "d", "code", "d-" + suffix)).andExpect(status().isOk());
    }
}
