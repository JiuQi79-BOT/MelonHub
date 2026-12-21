package com.melonhub.rbac.requirements.g_identity;

import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 验证课程管理员日志的分页契约及授权域隔离。 对应需求：R25（见 doc/requirements.md）。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
@Transactional
class R25_IdentityCourseAuditIntegrationTest {
    private static final String SYSTEM = "course-project-management";
    private static final String AUDIT_PATH = "/auth/audit-logs";
    private static final String TEST_PASSWORD = "fixture-only-identity-password";

    @Autowired MockMvc mvc;
    @Autowired RbacUseCase rbac;
    @Autowired IdentityUseCase identity;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired AuditSealUseCase sealer;

    @Test
    @DisplayName("R25 GET /auth/audit-logs 仅返回持有 AV 权限部门内的课程业务日志")
    void queriesOnlyCourseBusinessEventsInAuthorizedDepartments() throws Exception {
        String suffix = Credentials.token().substring(0, 12);
        String username = "audit-" + suffix;
        long department = rbac.department(new Requests.Department("课程部门", "audit-dept-" + suffix), null, "test");
        long otherDepartment = rbac.department(new Requests.Department("其他部门", "audit-other-" + suffix), null, "test");
        long app = application(SYSTEM);
        long otherApp = application("audit-app-" + suffix);
        long admin = rbac.role(new Requests.Role("课程管理员", "admin", ""), null, department, app, "test");
        long permission = rbac.permission(new Requests.Permission("查看课程日志", "AV", "audit", "view"),
                null, department, app, "test");
        rbac.rolePermissions(admin, department, app, List.of(permission), "test");
        long user = identity.provisionUser(new Requests.User("审计测试教师", username, "", List.of(department, otherDepartment)),
                TEST_PASSWORD, "test");
        rbac.userRoles(user, department, app, List.of(admin), "test");

        rbac.audit(username, "score_changed", "课程日志甲", department, app);
        rbac.audit(username, "group_changed", "课程日志乙", department, app);
        rbac.audit(username, "USER_ROLES_UPDATED", "课程日志平台授权", department, app);
        rbac.audit(username, "roster_changed", "课程日志其他部门", otherDepartment, app);
        rbac.audit(username, "milestone_changed", "课程日志其他软件", department, otherApp);
        String token = "Bearer " + identity.login(username, TEST_PASSWORD, List.of(SYSTEM)).get("accessToken");

        mvc.perform(get("/auth/api-permissions/listAuditLogs").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(AUDIT_PATH).header("Authorization", token).param("pageSize", "1")
                        .param("actorId", Long.toString(user)).param("actor", "审计测试教师")
                        .param("target", "课程日志"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.pageSize").value(1)).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].target").value("课程日志乙"))
                .andExpect(jsonPath("$.items[0].type").value("group_changed"))
                .andExpect(jsonPath("$.items[0].at").isString())
                .andExpect(jsonPath("$.items[0].actor.id").value(user))
                .andExpect(jsonPath("$.items[0].actor.roles[0]").value("admin"));
        mvc.perform(get(AUDIT_PATH).header("Authorization", token).param("target", "没有匹配的日志"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(AUDIT_PATH).header("Authorization", token).param("page", "0"))
                .andExpect(status().isBadRequest());
        long parent = rbac.role(new Requests.Role("审计授权源", "audit-parent", ""), null, department, app, "test");
        rbac.rolePermissions(parent, department, app, List.of(permission), "test");
        rbac.rolePermissions(admin, department, app, List.of(), "test");
        rbac.roleParents(admin, department, app, List.of(parent), "test");
        mvc.perform(get(AUDIT_PATH).header("Authorization", token).param("actorId", Long.toString(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2));
        rbac.roleStatus(parent, department, app, false, "test");
        mvc.perform(get("/auth/api-permissions/listAuditLogs").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(get(AUDIT_PATH).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get(AUDIT_PATH)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("R25 POST /auth/audit-logs 按应用隔离幂等键并返回可查询的哈希审计记录")
    void writesIdempotentCourseAuditWithinItsApplication() throws Exception {
        String suffix = Credentials.token().substring(0, 12);
        String username = "audit-write-" + suffix;
        long department = rbac.department(new Requests.Department("课程写入部门", "audit-write-dept-" + suffix), null, "test");
        long course = application(SYSTEM);
        long other = application("audit-write-other-" + suffix);
        long role = rbac.role(new Requests.Role("课程审计角色", "audit-write-" + suffix, ""), null, department, course, "test");
        long permission = rbac.permission(new Requests.Permission("课程审计", "AV", "audit", "view"),
                null, department, course, "test");
        rbac.rolePermissions(role, department, course, List.of(permission), "test");
        long user = identity.provisionUser(new Requests.User("审计写入教师", username, "", List.of(department)),
                TEST_PASSWORD, "test");
        rbac.userRoles(user, department, course, List.of(role), "test");
        String token = "Bearer " + identity.login(username, TEST_PASSWORD, List.of(SYSTEM)).get("accessToken");
        String courseKey = (String) rbac.createKey(course, new Requests.ApiKey("课程审计调用", null), "test").get("apiKey");
        String otherKey = (String) rbac.createKey(other, new Requests.ApiKey("其他应用审计调用", null), "test").get("apiKey");
        String requestId = UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("requestId", requestId, "type", "score_changed", "objectType", "course",
                "objectId", "cpm-course-42", "target", "课程 42", "before", Map.of("score", 70), "after", Map.of("score", 80));

        rbac.audit(username, "OTHER_APPLICATION_EVENT", "其他应用事件", department, other);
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

    private long application(String code) {
        return ((Number) rbac.application(new Requests.Application("审计测试软件", code, ""), "test").get("id")).longValue();
    }
}
