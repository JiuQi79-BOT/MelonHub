package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dto.Requests;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R18_OperatorsCannotGrantFunctionsTheyDoNotHoldIntegrationTest extends R18_AdminRoleIntegrationFixture {
    @DisplayName("R18 管理员不可在角色中授予自己不拥有的功能")
    @Test void operatorsCannotGrantFunctionsTheyDoNotHold() throws Exception {
        String managerRole = role(ROLE_EDITOR, EDITOR_FUNCTIONS);
        String manager = login(account("editor", managerRole, null));
        as(manager, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(OUTSIDE_CODE + suffix, OUTSIDE_NAME, "", AUDITOR_FUNCTIONS))
                .andExpect(status().isForbidden());
        as(manager, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(ALLOWED_CODE + suffix, ALLOWED_NAME, "", PERMITTED_DELEGATION))
                .andExpect(status().isOk());
        as(root, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate(INVALID_CODE + suffix, INVALID_NAME, "", UNKNOWN_FUNCTION))
                .andExpect(status().isBadRequest());
        as(root, post("/api/admin/accounts"), Map.of("username", UNKNOWN_ROLE_USER + suffix.toLowerCase(Locale.ROOT), "role", UNKNOWN_ROLE, "password", PASSWORD))
                .andExpect(status().isBadRequest());
    }
}
