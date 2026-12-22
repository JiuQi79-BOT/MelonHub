package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** R16 独立用例。 */
class R16_AccountNamesWithAtSignsAndDotsStillSupportLoginIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 含 @ 和 . 的管理员账号名支持正常登录")
    @Test
    void accountNamesWithAtSignsAndDotsStillSupportLogin() throws Exception {
        String root = login(account(AdminPrincipal.SUPER_ADMIN, null));
        String name = "ops." + suffix + "@corp.example";
        mvc.perform(post("/api/admin/accounts").header("Authorization", root).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", name, "role", "ADMIN", "password", PASSWORD)))).andExpect(status().isOk());
        mvc.perform(put("/api/admin/accounts/" + auth.principal(name).id() + "/password").header("Authorization", root).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("password", PASSWORD + "-reset")))).andExpect(status().isOk());
        mvc.perform(post("/api/admin/accounts/" + auth.principal(name).id() + "/unlock").header("Authorization", root)).andExpect(status().isOk());
        attempt(name, PASSWORD + "-reset").andExpect(status().isOk());
        mvc.perform(delete("/api/admin/accounts/" + auth.principal(name).id()).header("Authorization", root)).andExpect(status().isOk());
        // A leading dot would make a path segment the guard refuses, so such a name is never accepted.
        mvc.perform(post("/api/admin/accounts").header("Authorization", root).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", ".hidden-" + suffix, "role", "ADMIN", "password", PASSWORD)))).andExpect(status().isBadRequest());
    }
}
