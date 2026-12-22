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

/** R02a 独立用例。 */
class R02a_ProfileImportCanPrecedeDepartmentAndCredentialSetupIntegrationTest extends R02a_UserBulkImportValidationIntegrationFixture {
    @DisplayName("R2a HTTP 导入可先建基础用户且不覆盖已有邮箱或成员关系")
    @Test
    void profileImportCanPrecedeDepartmentAndCredentialSetup() throws Exception {
        String existingExternalId = "source-existing-" + suffix;
        String newExternalId = "source-new-" + suffix;
        long existingId = r.user(new Requests.User("原姓名", existingExternalId, "source@example.com", List.of(d1)), null, "test");
        String token = login(account(AdminPrincipal.ADMIN, null));

        mvc.perform(post("/api/admin/users/import").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("users", List.of(
                                Map.of("name", "更新姓名", "externalId", existingExternalId, "departmentCodes", List.of()),
                                Map.of("name", "新员工", "externalId", newExternalId, "departmentCodes", List.of()))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.updated").value(1))
                .andExpect(jsonPath("$.failed").isEmpty());

        assertThat(cipher.decrypt(db.queryForObject("SELECT name FROM users WHERE id=?", String.class, existingId))).isEqualTo("更新姓名");
        assertThat(db.queryForObject("SELECT email FROM users WHERE id=?", String.class, existingId)).isEqualTo("source@example.com");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM memberships WHERE user_id=?", Long.class, existingId)).isEqualTo(1);
        Long newUserId = db.queryForObject("SELECT id FROM users WHERE external_id=?", Long.class, newExternalId);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM memberships WHERE user_id=?", Long.class, newUserId)).isZero();
    }
}
