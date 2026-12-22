package com.melonhub.rbac.security;

import com.melonhub.rbac.service.port.common.ApplicationKeyAuthenticator;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.LongToIntFunction;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

/** 用 Spring Security 的 AuthenticationProvider 验证管理员会话和应用密钥。 */
final class ApiRequestAuthenticationProvider implements AuthenticationProvider {
    private static final Logger log = LoggerFactory.getLogger(ApiRequestAuthenticationProvider.class);
    private final ApplicationKeyAuthenticator keys;
    private final Function<String, AdminPrincipal> legacyAdministrator;
    private final ConsoleIdentityUseCase console;
    private final GlobalRateLimiter global;
    private final LongToIntFunction applicationLimits;
    private final boolean unifiedConsoleEnabled;

    ApiRequestAuthenticationProvider(
            ApplicationKeyAuthenticator keys,
            Function<String, AdminPrincipal> legacyAdministrator,
            ConsoleIdentityUseCase console,
            GlobalRateLimiter global,
            LongToIntFunction applicationLimits,
            boolean unifiedConsoleEnabled) {
        this.keys = keys;
        this.legacyAdministrator = legacyAdministrator;
        this.console = console;
        this.global = global;
        this.applicationLimits = applicationLimits;
        this.unifiedConsoleEnabled = unifiedConsoleEnabled;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        HttpServletRequest request = ((ApiRequestAuthentication) authentication).request();
        try {
            return authenticateRequest(request);
        } catch (ApiException failure) {
            throw new ApiAuthenticationException(failure);
        } catch (DataAccessException failure) {
            log.warn("Authentication storage unavailable: {}", failure.getClass().getSimpleName());
            throw new ApiAuthenticationException(
                    ApiException.busy("SERVICE_BUSY", "服务繁忙，请稍后重试"));
        }
    }

    private Authentication authenticateRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/v1/")) {
            ApplicationCaller caller = keys.application(request.getHeader("X-API-Key"));
            int limit = applicationLimits.applyAsInt(caller.applicationId());
            if (!global.tryAcquire("app", String.valueOf(caller.applicationId()), limit, 1)) {
                throw ApiException.rateLimited("调用频率超过平台限制，请稍后重试");
            }
            request.setAttribute(ApplicationCaller.ATTRIBUTE, caller);
            return authenticated(caller);
        }
        String header = request.getHeader("Authorization");
        if (path.startsWith("/api/admin/") && (unifiedConsoleEnabled
                || header != null && header.startsWith("Bearer ") && header.indexOf('.') >= 0)) {
            return setAdministrator(request, console.operator(header));
        }
        return setAdministrator(request, legacyAdministrator.apply(header));
    }

    static boolean requiresAuthentication(HttpServletRequest request) {
        String path = request.getRequestURI();
        String lower = path.toLowerCase(Locale.ROOT);
        return (lower.equals("/api") || lower.startsWith("/api/"))
                && !path.equals("/api/health") && !loginPath(path) && !path.startsWith("/api/auth/console/");
    }

    static boolean loginPath(String path) {
        return path.equals("/auth/login") || path.equals("/api/auth/login")
                || path.equals("/api/auth/console/login");
    }

    private static Authentication setAdministrator(HttpServletRequest request, AdminPrincipal principal) {
        request.setAttribute(AdminAccess.ATTRIBUTE, principal);
        return authenticated(principal);
    }

    private static Authentication authenticated(Object principal) {
        return new PreAuthenticatedAuthenticationToken(principal, null, List.of());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return ApiRequestAuthentication.class.isAssignableFrom(authentication);
    }
}
