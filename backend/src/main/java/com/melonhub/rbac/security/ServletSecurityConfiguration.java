package com.melonhub.rbac.security;

import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFilter;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;

/** MVC 的无状态安全链，沿用服务端签发的令牌、应用密钥与现有响应格式。 */
@Configuration(proxyBeanMethods = false)
class ServletSecurityConfiguration {
    @Bean
    SecurityFilterChain apiSecurity(
            HttpSecurity http,
            ApiRequestContextFilter requestContext,
            ApiRequestAuthenticationProvider authenticationProvider) throws Exception {
        RequestMatcher protectedApi = ApiRequestAuthenticationProvider::requiresAuthentication;
        AuthenticationFilter authenticationFilter = new AuthenticationFilter(
                new ProviderManager(List.of(authenticationProvider)), ApiRequestAuthentication::new);
        authenticationFilter.setRequestMatcher(protectedApi);
        authenticationFilter.setSecurityContextRepository(
                new RequestAttributeSecurityContextRepository());
        authenticationFilter.setSuccessHandler(new AuthenticationSuccessHandler() {
            @Override
            public void onAuthenticationSuccess(
                    HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
                throw new IllegalStateException("成功认证请求应继续进入 MVC 处理链");
            }

            @Override
            public void onAuthenticationSuccess(
                    HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain, Authentication authentication) throws IOException, ServletException {
                if (authentication.getPrincipal() instanceof AdminPrincipal principal) {
                    MDC.put("actorId", String.valueOf(principal.id()));
                }
                chain.doFilter(request, response);
            }
        });
        authenticationFilter.setFailureHandler(requestContext::rejectAuthentication);
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(AbstractHttpConfigurer::disable)
                .cors(cors -> { })
                .exceptionHandling(errors -> errors.authenticationEntryPoint(requestContext::rejectAuthentication))
                .addFilterAfter(requestContext, SecurityContextHolderFilter.class)
                .addFilterBefore(authenticationFilter, AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(routes -> routes
                        .requestMatchers(protectedApi).authenticated()
                        .anyRequest().permitAll())
                .build();
    }

    @Bean
    ApiRequestAuthenticationProvider apiRequestAuthenticationProvider(
            AuthUseCase auth,
            ConsoleIdentityUseCase console,
            GlobalRateLimiter global,
            ApplicationRateLimits applicationLimits,
            @Value("${melonhub.identity.unified-console-enabled:false}") boolean unifiedConsoleEnabled) {
        return new ApiRequestAuthenticationProvider(auth, auth::admin, console, global,
                applicationLimits::limit, unifiedConsoleEnabled);
    }

    @Bean
    WebSecurityCustomizer apiFirewallErrors(ApiRequestContextFilter requestContext) {
        return security -> security.requestRejectedHandler(
                requestContext::rejectInvalidRequest);
    }

    /** 过滤器由 Spring Security 调用，关闭 Servlet 容器对同一个 Bean 的自动注册。 */
    @Bean
    FilterRegistrationBean<ApiRequestContextFilter> requestContextServletRegistration(
            ApiRequestContextFilter requestContext) {
        FilterRegistrationBean<ApiRequestContextFilter> registration = new FilterRegistrationBean<>(requestContext);
        registration.setEnabled(false);
        return registration;
    }
}
