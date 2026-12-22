package com.melonhub.rbac.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.service.port.common.Authorizer;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.WebFilterChainProxy;
import org.springframework.security.web.server.authentication.AuthenticationWebFilter;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatcher;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** FullPower 独立 Reactor Netty 服务使用无状态 Spring Security 安全链。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
class ReactiveSecurityConfiguration {
    private static final Logger log = LoggerFactory.getLogger(ReactiveSecurityConfiguration.class);
    static final String ME = "/auth/me";
    static final String PERMISSION = "/auth/permissions/{permission}";
    static final String OPERATIONS = "/auth/api-permissions";
    static final String OPERATION = "/auth/api-permissions/{operationId}";

    @Bean
    WebFilterChainProxy identitySecurityFilter(ReactiveIdentityUseCase identity, ObjectMapper json) {
        ServerWebExchangeMatcher reads = ServerWebExchangeMatchers.pathMatchers(
                HttpMethod.GET, ME, PERMISSION, OPERATIONS, OPERATION);
        ReactiveAuthenticationManager manager = credentials -> Mono.defer(() ->
                        identity.authenticate((String) credentials.getCredentials(), (String) credentials.getPrincipal()))
                .<Authentication>map(view -> new PreAuthenticatedAuthenticationToken(view, null, List.of()))
                .onErrorMap(IdentityReadFailure::new);
        AuthenticationWebFilter authentication = new AuthenticationWebFilter(manager);
        authentication.setRequiresAuthenticationMatcher(reads);
        authentication.setServerAuthenticationConverter(exchange -> {
            HttpHeaders headers = exchange.getRequest().getHeaders();
            return Mono.just(UsernamePasswordAuthenticationToken.unauthenticated(
                    headers.getFirst("X-MelonHub-Application"), headers.getFirst(HttpHeaders.AUTHORIZATION)));
        });
        authentication.setAuthenticationFailureHandler(
                (exchange, failure) -> reject(exchange.getExchange(), failure.getCause(), json));

        SecurityWebFilterChain chain = ServerHttpSecurity.http()
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .headers(ServerHttpSecurity.HeaderSpec::disable)
                .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .addFilterAt((exchange, next) -> {
                    try {
                        Authorizer.path(exchange.getRequest().getURI().getRawPath());
                    } catch (ApiException failure) {
                        return reject(exchange, failure, json);
                    }
                    String requestId = Authorizer.requestId(exchange.getRequest().getHeaders().getFirst("X-Request-Id"));
                    ServerWebExchange traced = exchange.mutate().request(
                            request -> request.headers(headers -> headers.set("X-Request-Id", requestId))).build();
                    return next.filter(traced).contextWrite(context -> context.put("requestId", requestId));
                }, SecurityWebFiltersOrder.FIRST)
                .addFilterAt(authentication, SecurityWebFiltersOrder.AUTHENTICATION)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                        (exchange, failure) -> reject(exchange, ApiException.unauthorized(), json)))
                .authorizeExchange(routes -> routes.matchers(reads).authenticated().anyExchange().permitAll())
                .build();
        WebFilterChainProxy proxy = new WebFilterChainProxy(chain);
        proxy.setExchangeRejectedHandler((exchange, failure) -> reject(exchange,
                new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "请求路径格式不正确"), json));
        return proxy;
    }

    private static Mono<Void> reject(ServerWebExchange exchange, Throwable failure, ObjectMapper json) {
        String requestId = Authorizer.requestId(exchange.getRequest().getHeaders().getFirst("X-Request-Id"));
        ApiException error;
        if (failure instanceof ApiException apiFailure) {
            error = apiFailure;
        } else {
            log.error("WebFlux requestId={} authentication failed: {}", requestId,
                    failure == null ? "unknown" : failure.getClass().getSimpleName());
            error = new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "服务暂时不可用");
        }
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(error.status());
        HttpHeaders headers = response.getHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Request-Id", requestId);
        headers.setCacheControl("no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        if (error.retryAfterSeconds() != null) {
            headers.set("Retry-After", error.retryAfterSeconds().toString());
        }
        return Mono.fromCallable(() -> json.writeValueAsBytes(Map.of(
                        "code", error.code(), "message", error.getMessage(), "requestId", requestId)))
                .map(response.bufferFactory()::wrap)
                .as(response::writeWith);
    }

    private static final class IdentityReadFailure extends AuthenticationException {
        IdentityReadFailure(Throwable cause) {
            super("身份请求认证失败", cause);
        }
    }
}
