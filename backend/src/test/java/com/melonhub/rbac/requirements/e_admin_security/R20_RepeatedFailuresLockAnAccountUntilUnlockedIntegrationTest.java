package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R20_RepeatedFailuresLockAnAccountUntilUnlockedIntegrationTest extends R20_LegacyAdminAuthAndSessionIntegrationFixture {
    @DisplayName("R20 旧管理员 连续 5 次登录失败锁定账号直至解锁")
    @Test void repeatedFailuresLockAnAccountUntilUnlocked() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        for (int i = 1; i < MAX_FAILURES; i++) attempt(user, WRONG_PREFIX + i).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(BAD_CREDENTIALS));
        attempt(user, WRONG_PREFIX + MAX_FAILURES).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(ACCOUNT_LOCKED));
        attempt(user, PASSWORD).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(ACCOUNT_LOCKED));
        auth.unlock(auth.principal(user).id(), ROOT);
        login(user);
        attempt(MISSING_PREFIX + suffix, PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(BAD_CREDENTIALS));
    }
}
