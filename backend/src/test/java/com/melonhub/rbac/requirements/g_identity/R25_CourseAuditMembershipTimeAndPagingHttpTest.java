package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class R25_CourseAuditMembershipTimeAndPagingHttpTest extends CourseIdentityHttpFixture {
    @Test
    void courseAuditInfersSingleMembershipAndFiltersByInclusiveTimeAndPaging() throws Exception {
        grantAuthority(AUDIT_READ);
        String key = (String) r.createKey(course, new Requests.ApiKey(KEY_NAME, null), ACTOR).get("apiKey");
        String token = courseToken();
        long secondDepartment = r.department(new Requests.Department("第二审计范围", DEPARTMENT_PREFIX + suffix), null, ACTOR);
        String scope = auditScope(user, course);
        call(put(scope), Map.of("departmentIds", List.of(d1, secondDepartment)), EMPTY);
        assertThat(view(scope).required("departmentIds").size()).isEqualTo(TWO_DEPARTMENTS);
        call(put(scope), Map.of("departmentIds", List.of(d1)), EMPTY);
        assertThat(view(scope).required("departmentIds").get(0).asLong()).isEqualTo(d1);
        call(put(scope), Map.of("departmentIds", List.of(d1, UNKNOWN)), MISSING);
        assertThat(view(scope).required("departmentIds").size()).isOne();
        call(put(auditScope(UNKNOWN, course)), Map.of("departmentIds", List.of(d1)), MISSING);
        call(get(auditScope(user, UNKNOWN)), null, MISSING);

        String requestId = UUID.randomUUID().toString();
        Requests.IdentityAuditWrite valid = event(requestId, OBJECT_ID, null);
        exchange(post(AUDIT).header(API_KEY, key), valid, UNAUTHORIZED);
        exchange(post(AUDIT).header(AUTHORIZATION, token), valid, UNAUTHORIZED);
        var write = post(AUDIT).header(AUTHORIZATION, token).header(API_KEY, key);
        exchange(write, event(BAD_UUID, OBJECT_ID, null), BAD);
        exchange(write, event(requestId, WRONG_OBJECT, null), BAD);
        exchange(write, event(requestId, OBJECT_ID, secondDepartment), FORBIDDEN);
        JsonNode first = exchange(write, valid, CREATED);
        long id = first.required("id").asLong();
        assertThat(first.required("actor").required("id").asLong()).isEqualTo(user);
        assertThat(exchange(write, event(requestId, OBJECT_ID, d1), CREATED).required("id").asLong()).isEqualTo(id);
        assertThat(db.queryForObject("SELECT department_id FROM audit_events WHERE id=?", Long.class, id)).isEqualTo(d1);
        db.update("UPDATE audit_events SET created_at=? WHERE id=?", Timestamp.from(Instant.parse(AUDIT_TIMESTAMP)), id);

        var query = get(AUDIT).header(AUTHORIZATION, token);
        JsonNode matched = exchange(query.param("from", BEFORE_TIMESTAMP).param("to", AFTER_TIMESTAMP)
                .param("actor", username()).param("actorId", String.valueOf(user)).param("target", TARGET_KEYWORD)
                .param("pageSize", ONE), null, OK);
        assertThat(matched.required("total").asInt()).isOne();
        assertThat(matched.required("items").get(0).required("id").asLong()).isEqualTo(id);
        assertThat(matched.required("items").get(0).required("after").required("score").asInt()).isEqualTo(AFTER.get("score"));
        JsonNode maximum = exchange(get(AUDIT).header(AUTHORIZATION, token).param("pageSize", LIMIT)
                .param("from", AUDIT_TIMESTAMP).param("to", AUDIT_TIMESTAMP), null, OK);
        assertThat(maximum.required("items").get(0).required("id").asLong()).isEqualTo(id);
        for (var filter : INVALID_AUDIT_FILTERS) {
            MockHttpServletRequestBuilder invalid = get(AUDIT).header(AUTHORIZATION, token);
            filter.forEach((name, value) -> invalid.param(name, value));
            exchange(invalid, null, BAD);
        }
    }
}
