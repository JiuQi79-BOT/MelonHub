package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 对应需求：R2a（见 doc/requirements.md）。 */
class R02a_UserBulkImportValidationIntegrationTest extends SecurityIntegrationSupport {

    @DisplayName("R2a HTTP 导入可先建基础用户且不覆盖已有邮箱或成员关系")
    @Test void profileImportCanPrecedeDepartmentAndCredentialSetup() throws Exception {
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

    @DisplayName("R2a 批量导入逐行报告非法数据而不整批失败")
    @Test void bulkImportReportsInvalidRowsInsteadOfRejectingTheRequest() throws Exception {
        String token = login(account(AdminPrincipal.ADMIN, null));
        List<Map<String, ? extends Object>> rows = java.util.Arrays.asList(
                Map.of("name", "导入一", "externalId", "imp-" + suffix, "departmentCodes", List.of("sec-" + suffix)),
                Map.of("name", "", "externalId", "imp2-" + suffix, "departmentCodes", List.of("sec-" + suffix)),
                Map.of("name", "缺部门", "externalId", "imp3-" + suffix),
                null);
        mvc.perform(post("/api/admin/users/import").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("users", rows))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.failed.length()").value(3))
                .andExpect(jsonPath("$.failed[0].line").value(2))
                .andExpect(jsonPath("$.failed[0].error").value(org.hamcrest.Matchers.containsString("name")))
                .andExpect(jsonPath("$.failed[1].error").value(org.hamcrest.Matchers.containsString("departmentCodes")))
                .andExpect(jsonPath("$.failed[2].line").value(4));
    }

    @org.springframework.beans.factory.annotation.Autowired private com.melonhub.rbac.security.integrity.RecordProtection cipher;
}
