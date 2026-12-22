package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import java.util.List;
import java.util.stream.Stream;

/** 对应需求：R22（见 doc/requirements.md）。 */
abstract class R22_ApiGuardSecurityIntegrationFixture extends SecurityIntegrationSupport {
    protected static final String HEALTH = "/api/health", USERS = "/api/admin/users";
    protected static final String ALLOWED_ORIGIN = "http://localhost:5174";
    protected static final String TRACE = "X-Request-Id", ACCEPTABLE = "trace-12345678", UNSAFE = "bad id with spaces";
    protected static final List<String> NON_CANONICAL = List.of("/api;x=1/admin/users", "/%61pi/admin/users",
            "/api/admin;x/users", "/api/%61dmin/departments", "/api/admin/../admin/users", "/api//admin/users",
            "/api/./admin/users", "/api/admin/users/", "/api/admin/users;jsessionid=1");
    protected static final List<String> PROTECTED_ROUTES = List.of("/api/anything", "/API/admin/users", "/api/v1/departments");
    protected static final List<String> ACCEPTED_TRACE_IDS = List.of("Trace._-", "a".repeat(64));
    protected static final List<String> REPLACED_TRACE_IDS = List.of("a".repeat(7), "a".repeat(65), UNSAFE);
    protected static final String SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'";

    static Stream<String> nonCanonicalPaths() {
        return NON_CANONICAL.stream();
    }
}
