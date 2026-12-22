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
class R16_ChangingOwnPasswordSignsOutOtherSessionsIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 修改本人密码保留当前会话并踢掉其他会话")
    @Test
    void changingOwnPasswordSignsOutOtherSessions() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        String first = login(user), second = login(user);
        mvc.perform(put("/api/auth/password").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", "not-the-password", "newPassword", PASSWORD + "-next")))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/auth/password").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", PASSWORD, "newPassword", PASSWORD + "-next")))).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", first)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", second)).andExpect(status().isUnauthorized());
        attempt(user, PASSWORD + "-next").andExpect(status().isOk());
    }
}
