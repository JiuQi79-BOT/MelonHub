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
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

class R22_RecordsMenuRequestWithoutCredentialsOrUserInputUnitTest extends R22_ApiGuardRequestLogUnitFixture {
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
}
