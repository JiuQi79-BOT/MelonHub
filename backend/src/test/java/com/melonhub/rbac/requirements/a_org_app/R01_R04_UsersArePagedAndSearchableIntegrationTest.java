package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_UsersArePagedAndSearchableIntegrationTest extends R02_UserLifecycleHttpFixture {
    @DisplayName("R2 多部门用户分页，页码及页大小归一化，关键词按字面匹配")
    @Test void usersArePagedAndSearchable() throws Exception {
        long other = secondDepartment();
        long person = create(USERS, new Requests.UserCreate(FULL_NAME, external + SECOND_PERSON, MAIL,
                List.of(d1, other, other), null), OK);
        for (int requested : PAGE_SIZES) {
            JsonNode result = call(get(USERS).param("keyword", external)
                    .param("page", String.valueOf(BELOW_FIRST_PAGE)).param("size", String.valueOf(requested)), null, OK);
            assertThat(result.path("total").asInt()).isEqualTo(2);
            assertThat(result.path("page").asInt()).isEqualTo(FIRST_PAGE);
            assertThat(result.path("size").asInt()).isEqualTo(NORMALIZED_SIZES.get(requested));
        }
        JsonNode match = call(get(USERS).param("keyword", external).param("departmentId", String.valueOf(other)), null, OK);
        assertThat(match.path("total").asInt()).isEqualTo(1);
        assertThat(match.path("items").path(0).path("id").asLong()).isEqualTo(person);
        assertThat(ids(match.path("items").path(0).path("departmentIds"))).containsExactlyInAnyOrder(d1, other);
        assertThat(call(get(USERS).param("keyword", NOT_A_WILDCARD), null, OK).path("items")).isEmpty();
        assertThat(call(get(USERS).param("keyword", external).param("page", String.valueOf(SECOND_PAGE))
                .param("size", "1"), null, OK).path("items")).hasSize(1);
        assertThat(call(get(USERS).param("keyword", external).param("page", String.valueOf(END_PAGE))
                .param("size", "1"), null, OK).path("items")).isEmpty();

        call(patch(USERS + "/" + person + STATUS), DISABLED, OK);
        assertThat(call(get(USERS).param("keyword", external).param("enabled", "false"), null, OK).path("total").asInt()).isEqualTo(1);
        assertThat(call(get(USERS).param("keyword", external).param("enabled", "true"), null, OK).path("total").asInt()).isEqualTo(1);
    }
}
