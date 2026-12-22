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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class R22_RetiresLegacyAdminLoginWhenUnifiedConsoleIsEnabledUnitTest extends R22_ApiGuardRequestLogUnitFixture {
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
