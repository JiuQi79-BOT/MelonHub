package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;

class R21_AuditQueriesAndExportsUseIdenticalScopeHttpTest extends AuditOperationsHttpFixture {
    @Test
    void auditQueriesAndExportsUseIdenticalScopeAndFiltersAcrossPages() throws Exception {
        String actor = seedAudit();
        String scoped = login(account(AdminPrincipal.APP_ADMIN, java.util.List.of(a1)));
        exchange(get(AUDIT), null, UNAUTHORIZED);
        exchange(get(EXPORT), null, UNAUTHORIZED);
        var query = get(AUDIT).header("Authorization", scoped).param("actor", actor).param("action", EVENT);
        JsonNode first = exchange(query.param("page", BELOW_MINIMUM).param("size", SIZE_ONE), null, OK);
        assertThat(first.required("total").asInt()).isEqualTo(2);
        assertThat(first.required("items").get(0).required("target").asText()).isEqualTo(NEWER);

        JsonNode second = exchange(get(AUDIT).header("Authorization", scoped).param("actor", actor)
                .param("page", PAGE_TWO).param("size", SIZE_ONE), null, OK);
        assertThat(second.required("items").get(0).required("target").asText()).isEqualTo(OLDER);
        JsonNode export = exchange(get(EXPORT).header("Authorization", scoped)
                .param("actor", actor).param("action", EVENT), null, OK);
        assertThat(export.required("items")).extracting(row -> row.required("target").asText())
                .containsExactly(NEWER, OLDER);
        JsonNode global = call(get(AUDIT).param("actor", actor).param("action", EVENT).param("page", PAGE_ONE), null, OK);
        assertThat(global.required("total").asInt()).isEqualTo(3);
        exchange(get(AUDIT).header("Authorization", scoped).param("from", INVALID_DATE), null, BAD);
        exchange(get(EXPORT).header("Authorization", scoped).param("to", INVALID_DATE), null, BAD);
    }
}
