package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class CourseIdentityHttpTest extends RequirementHttpSupport {
    private static final String COURSE = "course-project-management", COURSE_NAME = "课程测试应用";
    private static final String IDENTITY_LOGIN = "/auth/login", ME = "/auth/me", AUDIT = "/auth/audit-logs";
    private static final String DIRECTORY = "/auth/departments", PROFILE = "/auth/users/";
    private static final String AUTHORIZATION = "Authorization", API_KEY = "X-API-Key";
    private static final String COURSE_LOGIN = "course.login", ORGANIZATION = "ORG_VIEW", USER_LOOKUP = "UL";
    private static final String AUDIT_VIEW = "AV", AUDIT_TYPE = "score_changed", OBJECT_TYPE = "course";
    private static final String TARGET_KEYWORD = "成绩记录", OBJECT_ID = "cpm-course-42", WRONG_OBJECT = "cpm-class-42";
    private static final String BAD_UUID = "------------------------------------";
    private static final String AUDIT_TIMESTAMP = "2026-01-05T08:00:00Z", REVERSED_TIMESTAMP = "2026-01-05T07:59:59Z";
    private static final String BEFORE_TIMESTAMP = "2026-01-05T07:00:00Z", AFTER_TIMESTAMP = "2026-01-05T09:00:00Z";
    private static final Map<String, Object> BEFORE = Map.of("score", 65), AFTER = Map.of("score", 80);
    private static final OperationInput LOOKUP = new OperationInput("lookupUser", "查看用户", Method.GET, "/users/{userId}", true, USER_LOOKUP);
    private static final OperationInput AUDIT_READ = new OperationInput("queryAuditLogs", "查看审计", Method.GET, AUDIT, true, AUDIT_VIEW);
    private static final String ZERO = "0", ONE = "1", MINUS_ONE = "-1", LIMIT = "100", PAST_LIMIT = "101";
    private static final List<Map<String, String>> INVALID_AUDIT_FILTERS = List.of(
            Map.of("page", ZERO), Map.of("pageSize", ZERO), Map.of("pageSize", PAST_LIMIT),
            Map.of("actorId", ZERO), Map.of("from", AUDIT_TIMESTAMP, "to", REVERSED_TIMESTAMP));
    private static final String DEPARTMENT_PREFIX = "course-dept-";
    private static final String SESSION_REVOKE = "/sessions", OTHER_APP_PREFIX = "s1-", OTHER_ROLE_PREFIX = "other-login-";
    private static final String KEY_NAME = "测试调用钥匙", PROFILE_MISSING = "unknown-";
    private static final int TWO_SESSIONS = 2, TWO_DEPARTMENTS = 2, PROFILE_FIELDS = 3;

    @Autowired private IdentityUseCase identity;
    private long course;
    private long loginPermission;

    @BeforeEach
    void provisionCourseApplication() throws Exception {
        course = ((Number) r.application(new Requests.Application(COURSE_NAME, COURSE, ""), ACTOR).get("id")).longValue();
        loginPermission = permission(course, null, COURSE_LOGIN, PermissionKind.LOGIN);
        user = identity.provisionUser(new Requests.User(PERSON, username(), "", List.of(d1)), PASSWORD, ACTOR);
        long loginRole = role("course-login-" + suffix, NONE, Set.of(loginPermission));
        call(put(grant(loginRole)), Map.of(), OK);
    }

    @Test
    void userLookupRequiresItsOwnMappedAuthorityAndReturnsOnlyTheDirectoryProfile() throws Exception {
        String token = courseToken();
        String profile = PROFILE + username();
        exchange(get(profile), null, UNAUTHORIZED);
        exchange(get(profile).header(AUTHORIZATION, token), null, FORBIDDEN);

        long operation = grantAuthority(LOOKUP);
        JsonNode found = exchange(get(profile).header(AUTHORIZATION, token), null, OK);
        assertThat(found.required("userId").asText()).isEqualTo(username());
        assertThat(found.required("no").asText()).isEqualTo(username());
        assertThat(found.required("name").asText()).isEqualTo(PERSON);
        assertThat(found.size()).isEqualTo(PROFILE_FIELDS);
        exchange(get(PROFILE + PROFILE_MISSING + suffix).header(AUTHORIZATION, token), null, MISSING);
        call(put(catalog(course) + "/" + operation + "/permissions"), new PermissionMapping(NONE), OK);
        exchange(get(profile).header(AUTHORIZATION, token), null, FORBIDDEN);
    }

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

    @Test
    void revokingIdentitySessionsReportsTheCountAndKeepsGlobalRoles() throws Exception {
        String sessions = USERS + "/" + user + SESSION_REVOKE;
        assertThat(call(delete(sessions), null, OK).required("revoked").asInt()).isZero();
        exchange(delete(sessions), null, UNAUTHORIZED);
        String auditor = login(account(AdminPrincipal.AUDITOR, null));
        exchange(delete(sessions).header(AUTHORIZATION, auditor), null, FORBIDDEN);
        call(delete(USERS + "/" + UNKNOWN + SESSION_REVOKE), null, MISSING);

        long otherPermission = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long otherRole = role(OTHER_ROLE_PREFIX + suffix, NONE, Set.of(otherPermission));
        call(put(grant(otherRole)), Map.of(), OK);
        String first = courseToken();
        String second = identityToken(OTHER_APP_PREFIX + suffix);
        exchange(get(ME).header(AUTHORIZATION, first), null, OK);
        exchange(get(ME).header(AUTHORIZATION, second), null, OK);
        assertThat(call(delete(sessions), null, OK).required("revoked").asInt()).isEqualTo(TWO_SESSIONS);
        exchange(get(ME).header(AUTHORIZATION, first), null, UNAUTHORIZED);
        exchange(get(ME).header(AUTHORIZATION, second), null, UNAUTHORIZED);
        assertThat(call(delete(sessions), null, OK).required("revoked").asInt()).isZero();
        exchange(get(ME).header(AUTHORIZATION, courseToken()), null, OK);
    }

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

    private long grantAuthority(OperationInput operation) throws Exception {
        long code = permission(course, loginPermission, operation.authorityCode(), PermissionKind.PAGE);
        long operationId = create(catalog(course), operation, CREATED);
        call(put(catalog(course) + "/" + operationId + "/permissions"), new PermissionMapping(Set.of(code)), OK);
        long authorityRole = role("course-" + operation.authorityCode().toLowerCase(java.util.Locale.ROOT) + "-" + suffix,
                NONE, Set.of(code));
        call(put(grant(authorityRole)), Map.of(), OK);
        return operationId;
    }

    private String username() {
        return external + "-course";
    }

    private String courseToken() throws Exception {
        return identityToken(COURSE);
    }

    private String identityToken(String application) throws Exception {
        return "Bearer " + exchange(post(IDENTITY_LOGIN), new Requests.IdentityLogin(username(), PASSWORD, List.of(application)), OK)
                .required("accessToken").asText();
    }

    private String auditScope(long subjectId, long applicationId) {
        return AUTH + "/users/" + subjectId + "/applications/" + applicationId + "/audit-scope";
    }

    private Requests.IdentityAuditWrite event(String requestId, String objectId, Long department) {
        return new Requests.IdentityAuditWrite(requestId, AUDIT_TYPE, OBJECT_TYPE, objectId, TARGET_KEYWORD, department, BEFORE, AFTER);
    }
}
