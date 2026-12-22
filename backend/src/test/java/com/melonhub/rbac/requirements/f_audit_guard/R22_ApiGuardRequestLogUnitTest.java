package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.security.ApiGuard;
import com.melonhub.rbac.security.ApplicationRateLimits;
import com.melonhub.rbac.security.GlobalRateLimiter;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerMapping;

/** 核对管理菜单请求的完成日志与脱敏边界。 对应需求：R22（见 doc/requirements.md）。 */
@ExtendWith(OutputCaptureExtension.class)
class R22_ApiGuardRequestLogUnitTest {
    private static final String REQUEST_ID = "menu-test-1234", TRACE_HEADER = "X-Request-Id";
    private static final String ACCOUNTS = "/api/admin/accounts/42", ACCOUNTS_ROUTE = "/api/admin/accounts/{id}";
    private static final String TOKEN = "private-test-token", SEARCH = "private-search-value";
    private static final String RETIRED_LOGIN = "/api/auth/login", RETIRED_CODE = "LEGACY_ADMIN_AUTH_RETIRED";
    private static final String LOG = "requestId=" + REQUEST_ID + " method=GET route=" + ACCOUNTS_ROUTE + " status=403 durationMs=";
    private static final int REQUEST_LIMIT = 10, FORBIDDEN_STATUS = 403, RETIRED_STATUS = 410;

    /** 记录实际完成的管理请求，日志使用路由模板而非用户输入。 */
    @Test
    @DisplayName("R22 / MH-06 管理菜单请求记录同一请求编号且省略凭据和用户输入")
    void recordsMenuRequestWithoutCredentialsOrUserInput(CapturedOutput output) throws Exception {
        ApiGuard guard = new ApiGuard(mock(AuthUseCase.class),
                mock(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class), new ObjectMapper(),
                mock(GlobalRateLimiter.class), mock(ApplicationRateLimits.class), REQUEST_LIMIT, false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", ACCOUNTS);
        request.addHeader(TRACE_HEADER, REQUEST_ID);
        request.addHeader("Authorization", "Bearer " + TOKEN);
        request.setQueryString("keyword=" + SEARCH);
        MockHttpServletResponse response = new MockHttpServletResponse();

        guard.doFilter(request, response, (incoming, outgoing) -> {
            incoming.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, ACCOUNTS_ROUTE);
            response.setStatus(FORBIDDEN_STATUS);
        });

        assertThat(response.getHeader(TRACE_HEADER)).isEqualTo(REQUEST_ID);
        assertThat(output.getOut())
                .contains(LOG)
                .doesNotContain("example-user", TOKEN, SEARCH);
    }

    /** 统一控制台启用后，旧管理员登录入口必须关闭。 */
    @Test
    @DisplayName("R22 统一身份控制台切换后拒绝旧管理员登录入口")
    void retiresLegacyAdminLoginWhenUnifiedConsoleIsEnabled() throws Exception {
        ApiGuard guard = new ApiGuard(mock(AuthUseCase.class),
                mock(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class), new ObjectMapper(),
                mock(GlobalRateLimiter.class), mock(ApplicationRateLimits.class), REQUEST_LIMIT, true);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", RETIRED_LOGIN);
        MockHttpServletResponse response = new MockHttpServletResponse();

        guard.doFilter(request, response, (incoming, outgoing) -> {
            throw new AssertionError("retired login must not reach its controller");
        });

        assertThat(response.getStatus()).isEqualTo(RETIRED_STATUS);
        assertThat(response.getContentType()).contains(MediaType.APPLICATION_JSON_VALUE);
        assertThat(response.getContentAsString()).contains(RETIRED_CODE);
    }
}
