package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_DirectoryEditsAndRenamesHaveNoRoleOrApplicationDimensionIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @Test
    void directoryEditsAndRenamesHaveNoRoleOrApplicationDimension() {
        long id = r.department(new Requests.Department("Temporary", "new-" + u1), null, "test");
        r.department(new Requests.Department("Updated", "edited-" + u1), id, "test");
        assertThat(r.departments(List.of(id))).singleElement().satisfies(row ->
                assertThat(row).containsEntry("name", "Updated").doesNotContainKeys("roleCount", "applicationId"));
        r.user(new Requests.User("Renamed", external + "-updated", "new@example.com", List.of(id)), u1, "test");
        assertThat(r.departmentUsers(id)).singleElement().satisfies(row ->
                assertThat(row).containsEntry("externalId", external + "-updated").doesNotContainKeys("roleIds", "activeDepartmentId"));
        assertThatThrownBy(() -> r.deleteDepartment(id, "test")).isInstanceOf(ApiException.class);
        r.deleteUser(u1, "test", List.of(id));
        r.deleteDepartment(id, "test");
        assertThat(r.departments(List.of(id))).isEmpty();
    }
}
