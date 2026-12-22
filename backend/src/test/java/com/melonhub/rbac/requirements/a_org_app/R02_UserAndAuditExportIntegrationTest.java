package com.melonhub.rbac.requirements.a_org_app;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R2、R21（见 doc/requirements.md）。 */
class R02_UserAndAuditExportIntegrationTest extends SecurityIntegrationSupport {
    private static final int ROW_COUNT = 205;
    private static final String PREFIX = "export-", NAME = "Export", ACTOR = "test";
    private static final String EVENT = "EXPORT_TEST", VISIBLE = "visible", HIDDEN = "hidden";
    private static final String USERS_EXPORT = "/api/admin/users/export", AUDIT_EXPORT = "/api/admin/audit/export";

    @DisplayName("R2/R21 用户与审计导出仅返回可见范围内的全部筛选行")
    @Test void exportsIncludeAllFilteredUsersAndOnlyVisibleAuditRows() throws Exception {
        String manager = account(AdminPrincipal.APP_ADMIN, List.of(a1));
        String bearer = "Bearer " + auth.login(new Requests.Login(manager, PASSWORD)).get("token");
        String keyword = PREFIX + suffix;
        for (int i = 0; i < ROW_COUNT; i++) r.user(new Requests.User(NAME, keyword + "-" + i, "", List.of()), null, ACTOR);
        mvc.perform(get(USERS_EXPORT).header("Authorization", bearer).param("keyword", keyword))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.items").isEmpty());
        String platform = login(account(AdminPrincipal.SUPER_ADMIN, null));
        mvc.perform(get(USERS_EXPORT).header("Authorization", platform).param("keyword", keyword))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(ROW_COUNT)).andExpect(jsonPath("$.items.length()").value(ROW_COUNT));
        r.audit(keyword, EVENT, VISIBLE, d1, a1, "");
        r.audit(keyword, EVENT, HIDDEN, d1, a2, "");
        mvc.perform(get(AUDIT_EXPORT).header("Authorization", bearer).param("actor", keyword))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].target").value(VISIBLE));
    }
}
