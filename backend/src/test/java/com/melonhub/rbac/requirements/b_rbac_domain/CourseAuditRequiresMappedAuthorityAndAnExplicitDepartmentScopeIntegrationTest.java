package com.melonhub.rbac.requirements.b_rbac_domain;

import java.util.HashMap;
import com.melonhub.rbac.service.port.constraint.*;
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
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class CourseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScopeIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void courseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScope() throws Exception {
        String username = "global-audit-" + suffix;
        long department = r.department(new Requests.Department("授权审计部门", "audit-scope-" + suffix), null, "test");
        user = identity.provisionUser(new Requests.User("审计验收", username, "", List.of(department, d1)), PASSWORD, "test");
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
        r.audit(username, "score_changed", "其他部门", d1, course);
        r.audit(username, "score_changed", "其他应用", department, a1);
        r.audit(username, "USER_ROLES_UPDATED", "普通平台审计", department, course);
        String key = (String) r.createKey(course, new Requests.ApiKey("审计写入", null), "test").get("apiKey");
        Map<String, Object> event = Map.of("requestId", java.util.UUID.randomUUID().toString(),
                "type", "score_changed", "objectType", "class", "objectId", "cpm-class-42", "target", "本部门",
                "departmentId", department, "before", Map.of("note", "text; after=still inside", "score", 70),
                "after", Map.of("courseId", "cpm-course-5", "score", 85));
        mvc.perform(post(auditPath).header("Authorization", token).header("X-API-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json(event)))
                .andExpect(status().isCreated());
        HashMap<String, Object> changedDepartment = new java.util.HashMap<>(event);
        changedDepartment.put("departmentId", d1);
        mvc.perform(post(auditPath).header("Authorization", token).header("X-API-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json(changedDepartment))).andExpect(status().isConflict());
        mvc.perform(get(auditPath).header("Authorization", token)).andExpect(status().isForbidden());

        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(course)));
        mvc.perform(put(scope).header("Authorization", scoped).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("departmentIds", List.of(department))))).andExpect(status().isForbidden());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        send(get(scope), null).andExpect(status().isOk()).andExpect(jsonPath("$.departmentIds[0]").value(department));
        mvc.perform(get(auditPath).header("Authorization", token).param("actorId", Long.toString(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].target").value("本部门"))
                .andExpect(jsonPath("$.items[0].before.note").value("text; after=still inside"))
                .andExpect(jsonPath("$.items[0].after.score").value(85))
                .andExpect(jsonPath("$.items[0].courseId").value("cpm-course-5"))
                .andExpect(jsonPath("$.items[0].classId").value("cpm-class-42"));
        send(put(mapping), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get(auditPath).header("Authorization", token)).andExpect(status().isForbidden());
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of())).andExpect(status().isNoContent());
        mvc.perform(get(auditPath).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk());
    }
}
