package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class R02a_ProfileImportCanPrecedeDepartmentAndCredentialSetupIntegrationTest extends R02a_UserBulkImportValidationIntegrationFixture {
    @DisplayName("R2a HTTP 导入可先建基础用户且不覆盖已有邮箱或成员关系")
    @Test void profileImportCanPrecedeDepartmentAndCredentialSetup() throws Exception {
        String existingExternalId = EXISTING + suffix;
        String newExternalId = NEW + suffix;
        long existingId = r.user(new Requests.User(ORIGINAL, existingExternalId, EMAIL, List.of(d1)), null, ACTOR);
        String token = login(account(AdminPrincipal.ADMIN, null));

        mvc.perform(post(IMPORT).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("users", profileRows(existingExternalId, newExternalId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.updated").value(1))
                .andExpect(jsonPath("$.failed").isEmpty());

        assertThat(cipher.decrypt(db.queryForObject("SELECT name FROM users WHERE id=?", String.class, existingId))).isEqualTo(UPDATED);
        assertThat(db.queryForObject("SELECT email FROM users WHERE id=?", String.class, existingId)).isEqualTo(EMAIL);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM memberships WHERE user_id=?", Long.class, existingId)).isEqualTo(1);
        Long newUserId = db.queryForObject("SELECT id FROM users WHERE external_id=?", Long.class, newExternalId);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM memberships WHERE user_id=?", Long.class, newUserId)).isZero();
    }
}
