package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02a_DepartmentScopeCannotImportProfilesOrCredentialsIntegrationTest extends R02a_UserBulkImportIntegrationFixture {
    @DisplayName("R2a 只有全量组织管理员可以调用两个用户导入入口")
    @Test void departmentScopeCannotImportProfilesOrCredentials() throws Exception {
        String scoped = OPERATOR + suffix;
        auth.createAccount(new Requests.Account(scoped, null, AdminPrincipal.ADMIN, PASSWORD, true, null,
                true, null, null, AdminPrincipal.MANAGER, false, List.of(d1)), ROOT);
        String token = login(scoped);
        var row = new Requests.UserImportRow(NAME, external + NEW_RECORD, null, List.of(DEPT_FIRST + suffix));
        exchange(post(PROFILE_IMPORT).header("Authorization", token), new Requests.UserImport(List.of(row)), FORBIDDEN);
        exchange(post(IDENTITY_IMPORT).header("Authorization", token), identity(row.externalId(), NAME, SHORT_PASSWORD, List.of(d1)), FORBIDDEN);
        assertThat(call(get(USERS).param("keyword", row.externalId()), null, OK).path("items")).isEmpty();
    }
}
