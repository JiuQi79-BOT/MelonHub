package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class R20_ChangingOwnPasswordSignsOutOtherSessionsIntegrationTest extends R20_LegacyAdminAuthAndSessionIntegrationFixture {
    @DisplayName("R20 旧管理员 修改本人密码保留当前会话并踢掉其他会话")
    @Test void changingOwnPasswordSignsOutOtherSessions() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        String first = login(user), second = login(user);
        mvc.perform(put("/api/auth/password").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", WRONG_CURRENT, "newPassword", NEXT_PASSWORD)))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/auth/password").header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", PASSWORD, "newPassword", NEXT_PASSWORD)))).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", first)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", second)).andExpect(status().isUnauthorized());
        attempt(user, NEXT_PASSWORD).andExpect(status().isOk());
    }
}
