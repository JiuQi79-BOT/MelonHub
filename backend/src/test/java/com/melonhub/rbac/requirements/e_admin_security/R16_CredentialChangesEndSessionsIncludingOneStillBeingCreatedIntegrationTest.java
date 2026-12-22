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
class R16_CredentialChangesEndSessionsIncludingOneStillBeingCreatedIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 凭据变更同步阻止并发登录以旧凭据建立会话")
    @Test
    void credentialChangesEndSessionsIncludingOneStillBeingCreated() throws Exception {
        String user = account(AdminPrincipal.ADMIN, null);
        String token = login(user);
        AccountRow checked = authDao.account(user).orElseThrow();
        auth.resetPassword(auth.principal(user).id(), new Requests.PasswordReset(PASSWORD + "-reset"), ROOT);
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        // A login that verified the old password just before the reset cannot create its session afterwards.
        assertThat(authDao.createSession(Credentials.hash(Credentials.token()), checked, Instant.now().plusSeconds(600), "127.0.0.1")).isZero();
        // Nor does a session row written with the old credential version authenticate.
        String late = Credentials.token();
        db.update("INSERT INTO admin_sessions(token_hash,account_id,expires_at,source_ip,credential_version) VALUES (?,?,TIMESTAMPADD(HOUR,1,CURRENT_TIMESTAMP),'127.0.0.1',?)",
                Credentials.hash(late), checked.id(), checked.credentialVersion());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + late)).andExpect(status().isUnauthorized());
        String body = attempt(user, PASSWORD + "-reset").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String fresh = "Bearer " + mapper.readTree(body).get("token").asText();
        AccountRow current = authDao.account(user).orElseThrow();
        auth.updateAccount(auth.principal(user).id(), new Requests.AccountUpdate(null, AdminPrincipal.AUDITOR, true, null), ROOT);
        mvc.perform(get("/api/auth/me").header("Authorization", fresh)).andExpect(status().isUnauthorized());
        assertThat(authDao.createSession(Credentials.hash(Credentials.token()), current, Instant.now().plusSeconds(600), "127.0.0.1")).isZero();
    }
}
