package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 对应需求：R2a（见 doc/requirements.md）。 */
class R02a_UserBulkImportValidationIntegrationTest extends SecurityIntegrationSupport {
    private static final String IMPORT = "/api/admin/users/import", ACTOR = "test";
    private static final String EXISTING = "source-existing-", NEW = "source-new-", DEPT = "sec-";
    private static final String ORIGINAL = "原姓名", UPDATED = "更新姓名", NEW_NAME = "新员工", EMAIL = "source@example.com";
    private static final String VALID_ROW = "导入一", MISSING_DEPARTMENTS = "缺部门";
    private static final String VALID_ID = "imp-", MISSING_NAME_ID = "imp2-", MISSING_DEPARTMENTS_ID = "imp3-";

    private List<Map<String, ?>> profileRows(String existing, String added) {
        return List.of(Map.of("name", UPDATED, "externalId", existing, "departmentCodes", List.of()),
                Map.of("name", NEW_NAME, "externalId", added, "departmentCodes", List.of()));
    }

    private List<Map<String, ?>> mixedRows() {
        return Arrays.asList(
                Map.of("name", VALID_ROW, "externalId", VALID_ID + suffix, "departmentCodes", List.of(DEPT + suffix)),
                Map.of("name", "", "externalId", MISSING_NAME_ID + suffix, "departmentCodes", List.of(DEPT + suffix)),
                Map.of("name", MISSING_DEPARTMENTS, "externalId", MISSING_DEPARTMENTS_ID + suffix), null);
    }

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

    @DisplayName("R2a 批量导入逐行报告非法数据而不整批失败")
    @Test void bulkImportReportsInvalidRowsInsteadOfRejectingTheRequest() throws Exception {
        String token = login(account(AdminPrincipal.ADMIN, null));
        mvc.perform(post(IMPORT).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("users", mixedRows()))))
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
