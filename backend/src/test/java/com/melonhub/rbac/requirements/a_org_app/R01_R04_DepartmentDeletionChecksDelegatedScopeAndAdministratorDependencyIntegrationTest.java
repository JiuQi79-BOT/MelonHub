package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class R01_R04_DepartmentDeletionChecksDelegatedScopeAndAdministratorDependencyIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R1 有部门范围的管理员阻止删除其关联的部门，并限制组织写入口")
    @Test void departmentDeletionChecksDelegatedScopeAndAdministratorDependency() throws Exception {
        String username = "dept-owner-" + suffix;
        auth.createAccount(new Requests.Account(username, null, AdminPrincipal.ADMIN, PASSWORD, true, null,
                true, null, null, AdminPrincipal.MANAGER, false, List.of(d1)), ROOT);
        String scoped = login(username);
        long other = create(DEPTS, new Requests.Department(NAME, DEPT + suffix), OK);
        assertThat(ids(exchange(get(DEPTS).header("Authorization", scoped), null, OK))).containsExactly(d1);
        call(delete(DEPTS + "/" + d1), null, CONFLICT);
        for (MockHttpServletRequestBuilder request : List.of(delete(DEPTS + "/" + d1), delete(DEPTS + "/" + other))) {
            exchange(request.header("Authorization", scoped), null, FORBIDDEN);
        }
        exchange(put(DEPTS + "/" + other).header("Authorization", scoped), new Requests.Department(UPDATED, EDITED + suffix), FORBIDDEN);
        exchange(post(DEPTS).header("Authorization", scoped), new Requests.Department(UPDATED, EDITED + suffix), FORBIDDEN);
        exchange(post(DEPARTMENT_IMPORT).header("Authorization", scoped), hierarchy(root()), FORBIDDEN);
        assertThat(item(DEPTS, other).path("name").asText()).isEqualTo(NAME);
    }
}
