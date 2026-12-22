package com.melonhub.rbac.requirements.e_admin_security;

import java.util.ArrayList;
import org.springframework.web.bind.annotation.RequestMethod;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.RequiresFunction;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Console endpoints are guarded by function, and the built-in roles keep the access the four fixed roles had. 对应需求：R18（见 doc/requirements.md）。 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
abstract class R18_AdminFunctionGuardIntegrationFixture {
    static final Set<String> ALL = Set.of("SUPER_ADMIN", "ADMIN", "APP_ADMIN", "AUDITOR");
    /** Which built-in roles passed each former check (AdminAccess.of/readApplication/writeApplication/platformWrite/superAdmin). */
    static final Map<String, Set<String>> FORMER_CHECK = Map.of(
            "ANY", ALL, "READ", ALL, "WRITE_APP", Set.of("SUPER_ADMIN", "ADMIN", "APP_ADMIN"),
            "PLATFORM", Set.of("SUPER_ADMIN", "ADMIN"), "SUPER", Set.of("SUPER_ADMIN"));
    /** The check every console endpoint made before functions existed, taken from the controllers at that time. */
    static final String FORMER_ACCESS = """
            GET /api/admin/departments ANY
            POST /api/admin/departments PLATFORM
            PUT /api/admin/departments/{id} PLATFORM
            DELETE /api/admin/departments/{id} PLATFORM
            GET /api/admin/applications ANY
            POST /api/admin/applications PLATFORM
            PUT /api/admin/applications/{id} PLATFORM
            PATCH /api/admin/applications/{id}/status PLATFORM
            DELETE /api/admin/applications/{id} PLATFORM
            GET /api/admin/applications/{id}/keys READ
            POST /api/admin/applications/{id}/keys WRITE_APP
            DELETE /api/admin/applications/{id}/keys/{keyId} WRITE_APP
            POST /api/admin/applications/{id}/rotate-key WRITE_APP
            GET /api/admin/users ANY
            GET /api/admin/users/export ANY
            POST /api/admin/users PLATFORM
            PUT /api/admin/users/{id} PLATFORM
            PATCH /api/admin/users/{id}/status PLATFORM
            DELETE /api/admin/users/{id} PLATFORM
            DELETE /api/admin/users/{id}/sessions PLATFORM
            GET /api/admin/audit/export ANY
            GET /api/admin/audit ANY
            GET /api/admin/applications/{id}/webhooks READ
            POST /api/admin/applications/{id}/webhooks WRITE_APP
            PUT /api/admin/webhooks/{id} WRITE_APP
            DELETE /api/admin/webhooks/{id} WRITE_APP
            GET /api/admin/webhooks/{id}/deliveries READ
            POST /api/admin/webhooks/{id}/test WRITE_APP
            POST /api/admin/users/import PLATFORM
            PUT /api/admin/applications/{id}/rate-limit PLATFORM
            GET /api/admin/search ANY
            GET /api/admin/system/status ANY
            GET /api/admin/audit/verify ANY
            GET /api/admin/accounts SUPER
            POST /api/admin/accounts SUPER
            PUT /api/admin/accounts/{id} SUPER
            PUT /api/admin/accounts/{id}/password SUPER
            POST /api/admin/accounts/{id}/mfa/reset SUPER
            POST /api/admin/accounts/{id}/unlock SUPER
            DELETE /api/admin/accounts/{id} SUPER
            """;

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @Autowired JdbcTemplate db;

    Map<String, HandlerMethod> consoleHandlers() {
        TreeMap<String, HandlerMethod> handlers = new TreeMap<String, HandlerMethod>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mappings.getHandlerMethods().entrySet()) {
            RequestMappingInfo info = entry.getKey();
            for (String pattern : info.getPathPatternsCondition().getPatternValues()) {
                if (!pattern.startsWith("/api/admin")) continue;
                for (RequestMethod method : info.getMethodsCondition().getMethods()) handlers.put(method + " " + pattern, entry.getValue());
            }
        }
        return handlers;
    }

}
