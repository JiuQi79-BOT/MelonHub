package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02a_UserBulkImportIntegrationTest extends R02a_UserBulkImportIntegrationFixture {
    @DisplayName("R2a 混合新建、更新与失败行，重放保留用户主键、组织关系及授权")
    @Test void bulkImportCreatesUpdatesAndReportsRowErrors() throws Exception {
        String existing = external + RECORD;
        String added = external + NEW_RECORD;
        String invalid = external + BAD_RECORD;
        long other = create(DEPTS, new Requests.Department(DEPT_NAME, DEPT_SECOND + suffix), OK);
        user = create(USERS, new Requests.UserCreate(NAME, existing, EMAIL, List.of(d1), null), OK);
        long role = role(ROLE, NONE, NONE);
        call(put(grant(role)), Map.of(), OK);
        var rows = new Requests.UserImport(List.of(
                new Requests.UserImportRow(NEW_NAME, added, EMAIL, List.of(DEPT_FIRST + suffix, DEPT_SECOND + suffix)),
                new Requests.UserImportRow(UPDATED, existing, UPDATED_EMAIL, List.of(DEPT_SECOND + suffix)),
                new Requests.UserImportRow(BAD_NAME, invalid, "", List.of(UNKNOWN_DEPT))));
        JsonNode first = call(post(PROFILE_IMPORT), rows, OK);
        assertResult(first, 1, 1, invalid);
        JsonNode profile = findUser(added);
        assertThat(profile.path("name").asText()).isEqualTo(NEW_NAME);
        assertThat(departments(profile)).containsExactlyInAnyOrder(d1, other);

        JsonNode replay = call(post(PROFILE_IMPORT), rows, OK);
        assertResult(replay, 0, 2, invalid);
        assertThat(findUser(added).path("id")).isEqualTo(profile.path("id"));
        JsonNode changed = findUser(existing);
        assertThat(changed.path("id").asLong()).isEqualTo(user);
        assertThat(changed.path("name").asText()).isEqualTo(UPDATED);
        assertThat(changed.path("email").asText()).isEqualTo(UPDATED_EMAIL);
        assertThat(departments(changed)).containsExactlyInAnyOrder(d1, other);
        assertThat(call(get(USERS).param("keyword", invalid), null, OK).path("items")).isEmpty();
        assertGrants(role);
    }
}
