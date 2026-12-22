package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dao.AuthDao.AccountRow;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.Credentials;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R20_ALoginCheckedAgainstADeletedAccountCannotOpenASessionForItsNamesakeIntegrationTest extends R20_LegacyAdminAuthAndSessionIntegrationFixture {
    @DisplayName("R20 旧管理员 删除账号后同名重建无法承接旧账号并发登录会话")
    @Test void aLoginCheckedAgainstADeletedAccountCannotOpenASessionForItsNamesake() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        AccountRow checked = authDao.account(user).orElseThrow();
        auth.deleteAccount(auth.principal(user).id(), ROOT);
        auth.createAccount(new Requests.Account(user, null, AdminPrincipal.AUDITOR, PASSWORD, true, null), ROOT);
        // A recreated login name has a different ID even when the credential version is the same.
        assertThat(auth.principal(user).id()).isNotEqualTo(checked.id());
        assertThat(authDao.account(user).orElseThrow().credentialVersion()).isEqualTo(checked.credentialVersion());
        assertThat(authDao.createSession(Credentials.hash(Credentials.token()), checked, Instant.now().plusSeconds(SESSION_SECONDS), IPV4_LOOPBACK)).isZero();
        attempt(user, PASSWORD).andExpect(status().isOk());
    }
}
