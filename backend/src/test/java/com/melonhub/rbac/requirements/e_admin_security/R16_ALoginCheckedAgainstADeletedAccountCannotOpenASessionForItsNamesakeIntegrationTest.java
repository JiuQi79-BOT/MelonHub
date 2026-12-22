package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.dao.AuthDao.AccountRow;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R16 独立用例。 */
class R16_ALoginCheckedAgainstADeletedAccountCannotOpenASessionForItsNamesakeIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 删除账号后同名重建无法承接旧账号并发登录会话")
    @Test
    void aLoginCheckedAgainstADeletedAccountCannotOpenASessionForItsNamesake() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        AccountRow checked = authDao.account(user).orElseThrow();
        auth.deleteAccount(auth.principal(user).id(), ROOT);
        auth.createAccount(new Requests.Account(user, null, AdminPrincipal.AUDITOR, PASSWORD, true, null), ROOT);
        // A recreated login name has a different ID even when the credential version is the same.
        assertThat(auth.principal(user).id()).isNotEqualTo(checked.id());
        assertThat(authDao.account(user).orElseThrow().credentialVersion()).isEqualTo(checked.credentialVersion());
        assertThat(authDao.createSession(Credentials.hash(Credentials.token()), checked, Instant.now().plusSeconds(600), "127.0.0.1")).isZero();
        attempt(user, PASSWORD).andExpect(status().isOk());
    }
}
