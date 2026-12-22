package com.melonhub.rbac.requirements.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 只负责准备本机受控会话、发请求和读回资源。业务预期留在每组用例中。 */
public abstract class RequirementHttpSupport extends SecurityIntegrationSupport {
    protected static final String ADMIN = "/api/admin", AUTH = ADMIN + "/authorization";
    protected static final String ROLES = AUTH + "/roles", RULES = AUTH + "/constraints";
    protected static final String USERS = ADMIN + "/users", APPS = ADMIN + "/applications";
    protected static final String DEPTS = ADMIN + "/departments", IMPORT = AUTH + "/role-grants/import";
    protected static final String GOVERNANCE = AUTH + "/governance", REQUEST = "/api/v1/global-access-requests";
    protected static final String LOGIN = "login", PAGE = "view", ACTION = "edit", ACTOR = "test";
    protected static final String PERSON = "测试用户", EXTERNAL = "uid-", ROLE = "reader", SECOND = "writer";
    protected static final long UNKNOWN = Long.MAX_VALUE;
    protected static final int OK = 200, CREATED = 201, EMPTY = 204, BAD = 400, UNAUTHORIZED = 401;
    protected static final int FORBIDDEN = 403, MISSING = 404, CONFLICT = 409;
    protected static final Set<Long> NONE = Set.of();

    protected String operator;
    protected String external;
    protected long user;

    @BeforeEach void administrator() throws Exception {
        operator = login(account(AdminPrincipal.SUPER_ADMIN, null));
        external = EXTERNAL + suffix;
        user = r.user(new Requests.User(PERSON, external, "", List.of()), null, ACTOR);
    }

    protected String nodes(long app) { return AUTH + "/applications/" + app + "/permissions"; }
    protected String grants() { return AUTH + "/users/" + user + "/roles"; }
    protected String grant(long role) { return grants() + "/" + role; }
    protected String effective(long app) { return AUTH + "/users/" + user + "/applications/" + app + "/permissions"; }
    protected String catalog(long app) { return AUTH + "/applications/" + app + "/api-catalog"; }
    protected String rolePath(long id) { return ROLES + "/" + id; }

    protected JsonNode call(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        return exchange(request.header("Authorization", operator), body, expected);
    }

    protected JsonNode exchange(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        var result = mvc.perform(request).andReturn();
        var response = result.getResponse();
        var bytes = response.getContentAsByteArray();
        JsonNode value = bytes.length == 0 ? MissingNode.getInstance() : mapper.readTree(bytes);
        assertThat(response.getStatus()).as("%s %s %s", result.getRequest().getMethod(),
                result.getRequest().getRequestURI(), value.path("code").asText()).isEqualTo(expected);
        return value;
    }

    protected JsonNode view(String path) throws Exception { return call(get(path), null, OK); }

    protected long create(String path, Object body, int expected) throws Exception {
        long id = call(post(path), body, expected).path("id").asLong();
        assertThat(id).isPositive();
        return id;
    }

    protected PermissionInput node(Long parent, String code, PermissionKind kind, boolean enabled) {
        return new PermissionInput(parent, code, code, kind, null, 0, enabled);
    }

    protected long permission(long app, Long parent, String code, PermissionKind kind) throws Exception {
        return create(nodes(app), node(parent, code, kind, true), CREATED);
    }

    protected RoleInput roleBody(String code, Set<Long> parents, Set<Long> permissions, boolean enabled) {
        return new RoleInput(code, code, null, enabled, parents, permissions);
    }

    protected long role(String code, Set<Long> parents, Set<Long> permissions) throws Exception {
        return create(ROLES, roleBody(code, parents, permissions, true), CREATED);
    }

    protected JsonNode item(String path, long id) throws Exception {
        for (JsonNode row : view(path)) if (row.path("id").asLong() == id) return row;
        throw new AssertionError(path + " 中缺少 " + id);
    }

    protected void assertAccess(long app, boolean allowed) throws Exception {
        assertThat(view(effective(app)).required("loginAllowed").booleanValue()).isEqualTo(allowed);
    }

    protected void assertGrants(long... expected) throws Exception {
        Set<Long> actual = new HashSet<>();
        JsonNode rows = view(grants());
        rows.forEach(row -> actual.add(row.required("roleId").longValue()));
        assertThat(rows.size()).isEqualTo(expected.length);
        assertThat(actual).containsExactlyInAnyOrderElementsOf(Arrays.stream(expected).boxed().toList());
    }
}
