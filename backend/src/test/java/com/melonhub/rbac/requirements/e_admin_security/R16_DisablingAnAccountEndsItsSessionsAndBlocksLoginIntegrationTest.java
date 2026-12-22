package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R16 独立用例。 */
class R16_DisablingAnAccountEndsItsSessionsAndBlocksLoginIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 停用管理员账号立即结束其会话并禁止登录")
    @Test
    void disablingAnAccountEndsItsSessionsAndBlocksLogin() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        String token = login(user);
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        auth.updateAccount(auth.principal(user).id(), new Requests.AccountUpdate(null, AdminPrincipal.ADMIN, false, null), ROOT);
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        attempt(user, PASSWORD).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
    }
}
