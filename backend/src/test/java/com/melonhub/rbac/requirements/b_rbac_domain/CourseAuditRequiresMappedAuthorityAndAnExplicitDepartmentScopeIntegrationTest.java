package com.melonhub.rbac.requirements.b_rbac_domain;

import java.util.HashMap;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class CourseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScopeIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void courseAuditRequiresMappedAuthorityAndAnExplicitDepartmentScope() throws Exception {
        String username = AUDIT_USER_PREFIX + suffix;
        long department = r.department(new Requests.Department(AUDIT_SCOPE_DEPARTMENT_NAME, AUDIT_SCOPE_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        user = identity.provisionUser(new Requests.User(AUDIT_VIEWER_NAME, username, EMPTY_TEXT, List.of(department, d1)), PASSWORD, ACTOR);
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
        r.audit(username, SCORE_CHANGE_EVENT, OTHER_DEPARTMENT_TARGET, d1, course);
        r.audit(username, SCORE_CHANGE_EVENT, OTHER_APP_NAME, department, a1);
        r.audit(username, PLATFORM_ROLE_UPDATE_EVENT, PLATFORM_AUDIT_TARGET, department, course);
        String key = (String) r.createKey(course, new Requests.ApiKey(AUDIT_WRITE_KEY_NAME, null), ACTOR).get("apiKey");
        Map<String, Object> event = Map.of("requestId", java.util.UUID.randomUUID().toString(),
                "type", SCORE_CHANGE_EVENT, "objectType", CLASS_OBJECT_TYPE, "objectId", AUDITED_CLASS_ID, "target", OWN_DEPARTMENT_TARGET,
                "departmentId", department, "before", CLASS_BEFORE,
                "after", CLASS_AFTER);
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content(json(event)))
                .andExpect(status().isCreated());
        HashMap<String, Object> changedDepartment = new java.util.HashMap<>(event);
        changedDepartment.put("departmentId", d1);
        mvc.perform(post(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).header(APPLICATION_KEY_HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content(json(changedDepartment))).andExpect(status().isConflict());
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());

        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(course)));
        mvc.perform(put(scope).header(AUTHORIZATION_HEADER, scoped).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("departmentIds", List.of(department))))).andExpect(status().isForbidden());
        send(put(scope), Map.of("departmentIds", List.of(department))).andExpect(status().isNoContent());
        send(get(scope), null).andExpect(status().isOk()).andExpect(jsonPath("$.departmentIds[0]").value(department));
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token).param("actorId", Long.toString(user)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].target").value(OWN_DEPARTMENT_TARGET))
                .andExpect(jsonPath("$.items[0].before.note").value(AUDIT_NOTE_WITH_SEPARATOR))
                .andExpect(jsonPath("$.items[0].after.score").value(UPDATED_CLASS_SCORE))
                .andExpect(jsonPath("$.items[0].courseId").value(RELATED_COURSE_ID))
                .andExpect(jsonPath("$.items[0].classId").value(AUDITED_CLASS_ID));
        send(put(mapping), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        send(put(mapping), new PermissionMapping(Set.of(audit))).andExpect(status().isOk());
        send(put(scope), Map.of("departmentIds", List.of())).andExpect(status().isNoContent());
        mvc.perform(get(IDENTITY_AUDIT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());
    }
}
