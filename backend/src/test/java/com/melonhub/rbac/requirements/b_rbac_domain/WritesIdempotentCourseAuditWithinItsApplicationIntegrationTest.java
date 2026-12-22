package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class WritesIdempotentCourseAuditWithinItsApplicationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    @org.junit.jupiter.api.DisplayName("R25 POST /auth/audit-logs 按应用隔离幂等键并返回可查询的哈希审计记录")
    void writesIdempotentCourseAuditWithinItsApplication() throws Exception {
        String username = AUDIT_WRITER_PREFIX + suffix;
        long department = r.department(new Requests.Department(AUDIT_WRITER_DEPARTMENT_NAME, AUDIT_WRITER_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        long other = a2;
        user = identity.provisionUser(new Requests.User(AUDIT_WRITER_NAME, username, EMPTY_TEXT, List.of(department)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long audit = permission(course, login, AUDIT_VIEW_AUTHORITY, PermissionKind.PAGE);
        long loginRole = role(Set.of(login), Set.of());
        long auditRole = role(Set.of(audit), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(auditRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String scope = userApplicationPath(course) + AUDIT_SCOPE;
        String catalogPath = catalogPath(course);
        long operation = responseId(send(post(catalogPath),
                QUERY_AUDIT)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        String mapping = catalogPath + "/" + operation + PERMISSION_RESOURCES;
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        String courseKey = (String) r.createKey(course, new Requests.ApiKey(COURSE_AUDIT_KEY_NAME, null), ACTOR).get("apiKey");
        String otherKey = (String) r.createKey(other, new Requests.ApiKey(FOREIGN_AUDIT_KEY_NAME, null), ACTOR).get("apiKey");
        String requestId = java.util.UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("requestId", requestId, "type", SCORE_CHANGE_EVENT, "objectType", COURSE_OBJECT_TYPE,
                "objectId", AUDITED_COURSE_ID, "target", AUDITED_COURSE_TARGET, "departmentId", department, "before", COURSE_BEFORE, "after", COURSE_AFTER);

        r.audit(username, FOREIGN_AUDIT_EVENT, FOREIGN_AUDIT_TARGET, department, other);
        Long otherEventId = db.queryForObject("SELECT MAX(id) FROM audit_events WHERE application_id=?", Long.class, other);
        db.update("UPDATE audit_events SET request_id=? WHERE id=?", requestId, otherEventId);

        MockHttpServletResponse first = mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long eventId = mapper.readTree(first.getContentAsByteArray()).get("id").asLong();
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(eventId));

        Map<String, Object> changedBody = Map.of("requestId", requestId, "type", SCORE_CHANGE_EVENT, "objectType", COURSE_OBJECT_TYPE,
                "objectId", AUDITED_COURSE_ID, "target", ALTERED_AUDIT_TARGET, "before", COURSE_BEFORE, "after", COURSE_AFTER);
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(changedBody)))
                .andExpect(status().isConflict());
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, otherKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                course, requestId)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                other, requestId)).isEqualTo(1);
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).param("target", AUDITED_COURSE_TARGET))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value(SCORE_CHANGE_EVENT));
        sealer.sealNow();
        Long sequence = db.queryForObject("SELECT seal_seq FROM audit_events WHERE id=?", Long.class, eventId);
        assertThat(sealer.verify(sequence, AUDIT_CHAIN_VERIFICATION_LIMIT).get("ok")).isEqualTo(true);
    }
}
