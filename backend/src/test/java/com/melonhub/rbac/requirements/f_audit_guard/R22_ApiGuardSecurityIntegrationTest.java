package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** 对应需求：R22（见 doc/requirements.md）。 */
class R22_ApiGuardSecurityIntegrationTest extends SecurityIntegrationSupport {
    private static final String HEALTH = "/api/health", USERS = "/api/admin/users";
    private static final String TRACE = "X-Request-Id", ACCEPTABLE = "trace-12345678", UNSAFE = "bad id with spaces";
    private static final List<String> NON_CANONICAL = List.of("/api;x=1/admin/users", "/%61pi/admin/users",
            "/api/admin;x/users", "/api/%61dmin/departments", "/api/admin/../admin/users", "/api//admin/users",
            "/api/./admin/users", "/api/admin/users/", "/api/admin/users;jsessionid=1");
    private static final List<String> PROTECTED_ROUTES = List.of("/api/anything", "/API/admin/users", "/api/v1/departments");
    private static final List<String> ACCEPTED_TRACE_IDS = List.of("Trace._-", "a".repeat(64));
    private static final List<String> REPLACED_TRACE_IDS = List.of("a".repeat(7), "a".repeat(65), UNSAFE);
    private static final String SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'";

    static Stream<String> nonCanonicalPaths() {
        return NON_CANONICAL.stream();
    }

    @ParameterizedTest
    @DisplayName("R22 非规范路径（分号/编码/双斜杠）不能绕过认证返回 400")
    @MethodSource("nonCanonicalPaths")
    void nonCanonicalPathsCannotBypassAuthentication(String path) throws Exception {
        mvc.perform(get(URI.create(path))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PATH"));
    }

    @DisplayName("R22 除健康检查与登录外所有 /api 路径默认拒绝未认证请求")
    @Test void everyApiPathExceptHealthAndLoginNeedsCredentials() throws Exception {
        for (String path : PROTECTED_ROUTES) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(HEALTH)).andExpect(status().isOk());
    }

    @DisplayName("R22 响应统一携带 X-Request-Id 与安全响应头")
    @Test void responsesCarryRequestIdAndSecurityHeaders() throws Exception {
        mvc.perform(get(HEALTH).header(TRACE, ACCEPTABLE))
                .andExpect(header().string(TRACE, ACCEPTABLE))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(USERS).header(TRACE, UNSAFE))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.requestId").exists())
                .andExpect(header().string(TRACE, org.hamcrest.Matchers.not(UNSAFE)));
    }

    @Test
    void requestIdLimitsAndUnauthorizedResponsesPreserveTraceCorrelation() throws Exception {
        for (String supplied : ACCEPTED_TRACE_IDS) {
            mvc.perform(get(USERS).header(TRACE, supplied))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(TRACE, supplied))
                    .andExpect(header().string("Content-Security-Policy", SECURITY_POLICY))
                    .andExpect(jsonPath("$.requestId").value(supplied));
        }

        for (String supplied : REPLACED_TRACE_IDS) {
            var response = mvc.perform(get(USERS).header(TRACE, supplied))
                    .andExpect(status().isUnauthorized()).andReturn().getResponse();
            String generated = response.getHeader(TRACE);
            assertThat(UUID.fromString(generated).toString()).isEqualTo(generated);
            assertThat(generated).isNotEqualTo(supplied);
            assertThat(mapper.readTree(response.getContentAsByteArray()).required("requestId").asText()).isEqualTo(generated);
        }
    }
}
