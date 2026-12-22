package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** R16 独立用例。 */
class R16_PasswordsBeyondSeventyTwoBytesAreRefusedInsteadOfTruncatedIntegrationTest extends R16_AdminAuthAndSessionIntegrationFixture {
    @DisplayName("R16 超过 72 UTF-8 字节的密码明确拒绝而非静默截断")
    @Test
    void passwordsBeyondSeventyTwoBytesAreRefusedInsteadOfTruncated() throws Exception {
        String longest = "a".repeat(72);
        String user = "bytes-" + suffix;
        auth.createAccount(new Requests.Account(user, null, AdminPrincipal.ADMIN, longest, true, null), ROOT);
        String body = attempt(user, longest).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = "Bearer " + mapper.readTree(body).get("token").asText();
        // BCrypt only reads 72 bytes; a longer password must not sign in as its prefix.
        attempt(user, longest + "b").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        String wide = "密".repeat(25);
        mvc.perform(put("/api/auth/password").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", longest, "newPassword", wide)))).andExpect(status().isBadRequest());
        assertThatThrownBy(() -> auth.createAccount(new Requests.Account("wide-" + suffix, null, AdminPrincipal.ADMIN, wide, true, null), ROOT))
                .isInstanceOf(ApiException.class).hasMessageContaining("72 字节");
    }
}
