package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R24_CourseDirectoryPaginationHttpTest extends CourseIdentityHttpFixture {
    @Test
    void courseDirectoryPaginatesAndDistinguishesMissingInvalidAndEmptyDepartments() throws Exception {
        long emptyDepartment = r.department(new Requests.Department("空部门", DEPARTMENT_PREFIX + suffix), null, ACTOR);
        String token = courseToken();
        String members = DIRECTORY + "/" + d1 + "/users";
        exchange(get(members).header(AUTHORIZATION, token), null, FORBIDDEN);

        long permission = permission(course, loginPermission, ORGANIZATION, PermissionKind.PAGE);
        call(put(grant(role("course-directory-" + suffix, NONE, Set.of(permission)))), Map.of(), OK);
        JsonNode directory = exchange(get(DIRECTORY).header(AUTHORIZATION, token).param("keyword", DEPARTMENT_PREFIX + suffix)
                .param("page", MINUS_ONE).param("pageSize", PAST_LIMIT), null, OK);
        assertThat(directory.required("page").asText()).isEqualTo(ONE);
        assertThat(directory.required("pageSize").asText()).isEqualTo(LIMIT);
        assertThat(directory.required("total").asInt()).isOne();
        assertThat(directory.required("items").get(0).required("id").asLong()).isEqualTo(emptyDepartment);
        exchange(get(DIRECTORY).header(AUTHORIZATION, token).param("parentId", ZERO), null, BAD);

        JsonNode matched = exchange(get(members).header(AUTHORIZATION, token).param("keyword", username())
                .param("pageSize", ZERO), null, OK);
        assertThat(matched.required("pageSize").asText()).isEqualTo(ONE);
        assertThat(matched.required("items").get(0).required("userId").asText()).isEqualTo(username());
        JsonNode empty = exchange(get(DIRECTORY + "/" + emptyDepartment + "/users").header(AUTHORIZATION, token), null, OK);
        assertThat(empty.required("total").asInt()).isZero();
        exchange(get(DIRECTORY + "/" + UNKNOWN + "/users").header(AUTHORIZATION, token), null, MISSING);
        exchange(get(DIRECTORY + "/" + ZERO + "/users").header(AUTHORIZATION, token), null, BAD);
    }
}
