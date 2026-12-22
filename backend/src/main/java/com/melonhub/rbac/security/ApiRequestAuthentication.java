package com.melonhub.rbac.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** Spring Security 中代表一次待验证 API 请求的认证凭据。 */
final class ApiRequestAuthentication extends AbstractAuthenticationToken {
    private final HttpServletRequest request;

    ApiRequestAuthentication(HttpServletRequest request) {
        super(List.of());
        this.request = request;
        setAuthenticated(false);
    }

    HttpServletRequest request() {
        return request;
    }

    @Override
    public Object getPrincipal() {
        return request.getRequestURI();
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
