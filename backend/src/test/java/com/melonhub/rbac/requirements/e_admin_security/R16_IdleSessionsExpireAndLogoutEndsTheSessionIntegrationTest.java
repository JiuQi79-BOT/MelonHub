package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R16 独立用例。 */
class R16_IdleSessionsExpireAndLogoutEndsTheSessionIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 管理员会话空闲超时失效且主动退出立即结束会话")
    @Test
    void idleSessionsExpireAndLogoutEndsTheSession() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        String idle = login(user), active = login(user);
        db.update("UPDATE admin_sessions SET last_seen_at=TIMESTAMPADD(MINUTE,-31,CURRENT_TIMESTAMP) WHERE token_hash=?", Credentials.hash(idle.substring(7)));
        mvc.perform(get("/api/auth/me").header("Authorization", idle)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header("Authorization", active)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", active)).andExpect(status().isUnauthorized());
    }
}
