package com.melonhub.rbac.requirements.g_identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

abstract class CourseIdentityHttpFixture extends RequirementHttpSupport {
    protected static final String COURSE = "course-project-management", COURSE_NAME = "课程测试应用";
    protected static final String IDENTITY_LOGIN = "/auth/login", ME = "/auth/me", AUDIT = "/auth/audit-logs";
    protected static final String DIRECTORY = "/auth/departments", PROFILE = "/auth/users/";
    protected static final String AUTHORIZATION = "Authorization", API_KEY = "X-API-Key";
    protected static final String COURSE_LOGIN = "course.login", ORGANIZATION = "ORG_VIEW", USER_LOOKUP = "UL";
    protected static final String AUDIT_VIEW = "AV", AUDIT_TYPE = "score_changed", OBJECT_TYPE = "course";
    protected static final String TARGET_KEYWORD = "成绩记录", OBJECT_ID = "cpm-course-42", WRONG_OBJECT = "cpm-class-42";
    protected static final String BAD_UUID = "------------------------------------";
    protected static final String AUDIT_TIMESTAMP = "2026-01-05T08:00:00Z", REVERSED_TIMESTAMP = "2026-01-05T07:59:59Z";
    protected static final String BEFORE_TIMESTAMP = "2026-01-05T07:00:00Z", AFTER_TIMESTAMP = "2026-01-05T09:00:00Z";
    protected static final Map<String, Object> BEFORE = Map.of("score", 65), AFTER = Map.of("score", 80);
    protected static final OperationInput LOOKUP = new OperationInput("lookupUser", "查看用户", Method.GET, "/users/{userId}", true, USER_LOOKUP);
    protected static final OperationInput AUDIT_READ = new OperationInput("queryAuditLogs", "查看审计", Method.GET, AUDIT, true, AUDIT_VIEW);
    protected static final String ZERO = "0", ONE = "1", MINUS_ONE = "-1", LIMIT = "100", PAST_LIMIT = "101";
    protected static final List<Map<String, String>> INVALID_AUDIT_FILTERS = List.of(
            Map.of("page", ZERO), Map.of("pageSize", ZERO), Map.of("pageSize", PAST_LIMIT),
            Map.of("actorId", ZERO), Map.of("from", AUDIT_TIMESTAMP, "to", REVERSED_TIMESTAMP));
    protected static final String DEPARTMENT_PREFIX = "course-dept-";
    protected static final String SESSION_REVOKE = "/sessions", OTHER_APP_PREFIX = "s1-", OTHER_ROLE_PREFIX = "other-login-";
    protected static final String KEY_NAME = "测试调用钥匙", PROFILE_MISSING = "unknown-";
    protected static final int TWO_SESSIONS = 2, TWO_DEPARTMENTS = 2, PROFILE_FIELDS = 3;

    @Autowired protected IdentityUseCase identity;
    protected long course;
    protected long loginPermission;

    @BeforeEach
    void provisionCourseApplication() throws Exception {
        course = ((Number) r.application(new Requests.Application(COURSE_NAME, COURSE, ""), ACTOR).get("id")).longValue();
        loginPermission = permission(course, null, COURSE_LOGIN, PermissionKind.LOGIN);
        user = identity.provisionUser(new Requests.User(PERSON, username(), "", List.of(d1)), PASSWORD, ACTOR);
        long loginRole = role("course-login-" + suffix, NONE, Set.of(loginPermission));
        call(put(grant(loginRole)), Map.of(), OK);
    }

    protected long grantAuthority(OperationInput operation) throws Exception {
        long code = permission(course, loginPermission, operation.authorityCode(), PermissionKind.PAGE);
        long operationId = create(catalog(course), operation, CREATED);
        call(put(catalog(course) + "/" + operationId + "/permissions"), new PermissionMapping(Set.of(code)), OK);
        long authorityRole = role("course-" + operation.authorityCode().toLowerCase(java.util.Locale.ROOT) + "-" + suffix,
                NONE, Set.of(code));
        call(put(grant(authorityRole)), Map.of(), OK);
        return operationId;
    }

    protected String username() {
        return external + "-course";
    }

    protected String courseToken() throws Exception {
        return identityToken(COURSE);
    }

    protected String identityToken(String application) throws Exception {
        return "Bearer " + exchange(post(IDENTITY_LOGIN), new Requests.IdentityLogin(username(), PASSWORD, List.of(application)), OK)
                .required("accessToken").asText();
    }

    protected String auditScope(long subjectId, long applicationId) {
        return AUTH + "/users/" + subjectId + "/applications/" + applicationId + "/audit-scope";
    }

    protected Requests.IdentityAuditWrite event(String requestId, String objectId, Long department) {
        return new Requests.IdentityAuditWrite(requestId, AUDIT_TYPE, OBJECT_TYPE, objectId, TARGET_KEYWORD, department, BEFORE, AFTER);
    }
}
