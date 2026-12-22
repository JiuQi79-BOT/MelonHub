package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R18 独立用例。 */
class R18_OperatorsCannotGrantFunctionsTheyDoNotHoldIntegrationTest extends R18_AdminRoleIntegrationFixture {
    @DisplayName("R18 管理员不可在角色中授予自己不拥有的功能")
    @Test
    void operatorsCannotGrantFunctionsTheyDoNotHold() throws Exception {
        String managerRole = role("ROLE_EDITOR", List.of("role.manage", "authorization.view"));
        String manager = login(account("editor", managerRole, null));
        as(manager, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate("WIDER_" + suffix, "wider", "", List.of("audit.view")))
                .andExpect(status().isForbidden());
        as(manager, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate("NARROW_" + suffix, "narrow", "", List.of("authorization.view")))
                .andExpect(status().isOk());
        as(root, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate("BAD_" + suffix, "bad", "", List.of("no.such.function")))
                .andExpect(status().isBadRequest());
        as(root, post("/api/admin/accounts"), Map.of("username", "unknown-role-" + suffix.toLowerCase(Locale.ROOT), "role", "NO_SUCH_ROLE", "password", PASSWORD))
                .andExpect(status().isBadRequest());
    }
}
