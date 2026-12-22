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
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class WritesIdempotentCourseAuditWithinItsApplicationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    @org.junit.jupiter.api.DisplayName("R25 POST /auth/audit-logs 按应用隔离幂等键并返回可查询的哈希审计记录")
    void writesIdempotentCourseAuditWithinItsApplication() throws Exception {
        String AUDIT_PATH = "/auth/audit-logs";
        String username = "audit-write-" + suffix;
        long department = r.department(new Requests.Department("课程写入部门", "audit-write-dept-" + suffix), null, "test");
        long other = a2;
        user = identity.provisionUser(new Requests.User("审计写入教师", username, "", List.of(department)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long audit = permission(course, login, "AV", PermissionKind.PAGE);
        long loginRole = role(Set.of(login), Set.of());
        long auditRole = role(Set.of(audit), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        send(put(grantPath(auditRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String auditPath = "/auth/audit-logs";
        String scope = AUTHORIZATION + "/users/" + user + "/applications/" + course + "/audit-scope";
        String catalogPath = AUTHORIZATION + "/applications/" + course + "/api-catalog";
        long operation = responseId(send(post(catalogPath),
                new OperationInput("queryAuditLogs", "查审计", Method.GET, "/audit-logs", true, "AV"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        String mapping = catalogPath + "/" + operation + "/permissions";
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        String courseKey = (String) r.createKey(course, new Requests.ApiKey("课程审计调用", null), "test").get("apiKey");
        String otherKey = (String) r.createKey(other, new Requests.ApiKey("其他应用审计调用", null), "test").get("apiKey");
        String requestId = java.util.UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("requestId", requestId, "type", "score_changed", "objectType", "course",
                "objectId", "cpm-course-42", "target", "课程 42", "departmentId", department, "before", Map.of("score", 70), "after", Map.of("score", 80));

        r.audit(username, "OTHER_APPLICATION_EVENT", "其他应用事件", department, other);
        Long otherEventId = db.queryForObject("SELECT MAX(id) FROM audit_events WHERE application_id=?", Long.class, other);
        db.update("UPDATE audit_events SET request_id=? WHERE id=?", requestId, otherEventId);

        MockHttpServletResponse first = mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long eventId = mapper.readTree(first.getContentAsByteArray()).get("id").asLong();
        mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(eventId));

        Map<String, Object> changedBody = Map.of("requestId", requestId, "type", "score_changed", "objectType", "course",
                "objectId", "cpm-course-42", "target", "课程 42 变更", "before", Map.of("score", 70), "after", Map.of("score", 80));
        mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", courseKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(changedBody)))
                .andExpect(status().isConflict());
        mvc.perform(post(AUDIT_PATH).header("Authorization", token).header("X-API-Key", otherKey)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                course, requestId)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM audit_events WHERE application_id=? AND request_id=?", Integer.class,
                other, requestId)).isEqualTo(1);
        mvc.perform(get(AUDIT_PATH).header("Authorization", token).param("target", "课程 42"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("score_changed"));
        sealer.sealNow();
        Long sequence = db.queryForObject("SELECT seal_seq FROM audit_events WHERE id=?", Long.class, eventId);
        assertThat(sealer.verify(sequence, 10_000).get("ok")).isEqualTo(true);
    }
}
