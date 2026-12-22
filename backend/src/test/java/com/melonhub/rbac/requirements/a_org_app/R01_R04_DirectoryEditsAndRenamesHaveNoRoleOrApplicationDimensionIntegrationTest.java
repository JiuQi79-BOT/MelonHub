package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_DirectoryEditsAndRenamesHaveNoRoleOrApplicationDimensionIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R1 部门增改与成员目录同步，并阻止删除有成员的部门")
    @Test void directoryEditsAndRenamesHaveNoRoleOrApplicationDimension() throws Exception {
        long dept = create(DEPTS, new Requests.Department(NAME, DEPT + suffix), OK);
        String path = DEPTS + "/" + dept;
        String directory = BUSINESS + "/" + dept + "/users";
        String key = createApp(APP).path("apiKey").asText();
        call(put(path), new Requests.Department(UPDATED, EDITED + suffix), OK);
        JsonNode updated = item(DEPTS, dept);
        assertThat(updated.path("name").asText()).isEqualTo(UPDATED);
        assertThat(updated.path("code").asText()).isEqualTo(EDITED + suffix);
        assertThat(updated.has("applicationId")).isFalse();
        assertThat(updated.has("roleCount")).isFalse();
        assertThat(usingKey(directory, key, OK)).isEmpty();

        call(put(USERS + "/" + user), new Requests.User(PERSON, external, "", List.of(dept)), OK);
        JsonNode member = usingKey(directory, key, OK).path(0);
        assertThat(member.path("externalId").asText()).isEqualTo(external);
        assertThat(member.has("roleIds")).isFalse();
        assertThat(member.has("activeDepartmentId")).isFalse();
        assertThat(item(DEPTS, dept).path("memberCount").asInt()).isEqualTo(1);
        call(delete(path), null, CONFLICT);

        call(put(USERS + "/" + user), new Requests.User(PERSON, external, "", List.of()), OK);
        call(delete(path), null, OK);
        assertThat(ids(view(DEPTS))).doesNotContain(dept);
        usingKey(directory, key, MISSING);
        call(delete(path), null, MISSING);
    }
}
