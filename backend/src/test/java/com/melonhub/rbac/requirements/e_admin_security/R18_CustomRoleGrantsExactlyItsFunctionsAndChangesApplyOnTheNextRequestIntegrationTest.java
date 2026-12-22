package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R18_CustomRoleGrantsExactlyItsFunctionsAndChangesApplyOnTheNextRequestIntegrationTest extends R18_AdminRoleIntegrationFixture {
    @DisplayName("R18 自定义管理员角色按功能授权且修改在下一次请求生效")
    @Test void customRoleGrantsExactlyItsFunctionsAndChangesApplyOnTheNextRequest() throws Exception {
        String code = role(AUDIT_ONLY, AUDITOR_FUNCTIONS);
        String token = login(account("auditonly", code, null));
        as(token, get("/api/auth/me"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value(code)).andExpect(jsonPath("$.roleName").value(AUDIT_ONLY))
                .andExpect(jsonPath("$.functions.length()").value(SINGLE_ASSIGNEE)).andExpect(jsonPath("$.functions[0]").value(AUDIT_VIEW));
        as(token, get("/api/admin/audit"), null).andExpect(status().isOk());
        as(token, get("/api/admin/departments"), null).andExpect(status().isForbidden());

        as(root, put("/api/admin/admin-roles/" + code), ADD_ORGANIZATION_VIEW)
                .andExpect(status().isOk());
        as(token, get("/api/admin/departments"), null).andExpect(status().isOk());
        as(token, post("/api/admin/departments"), Map.of("name", "x", "code", "x-" + suffix)).andExpect(status().isForbidden());
        as(root, get("/api/admin/admin-roles"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='" + code + "')].accountCount").value(SINGLE_ASSIGNEE));
    }
}
