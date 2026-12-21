package com.melonhub.rbac.config;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.security.GlobalRateLimiter;
import com.melonhub.rbac.security.RateLimiter;
import com.melonhub.rbac.service.port.common.Authorizer;
import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase;
import jakarta.validation.Validator;
import java.util.*;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.codec.DecodingException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.web.reactive.function.server.*;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

@Configuration(proxyBeanMethods = false)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveRoutes {
    private static final org.slf4j.Logger log = LoggerFactory.getLogger(ReactiveRoutes.class);
    private static final DefaultRedisScript<Long> HIT = new DefaultRedisScript<>(
            "local n=redis.call('INCR',KEYS[1]) if n==1 then redis.call('EXPIRE',KEYS[1],61) end return n", Long.class);
    private final Validator validator;
    private final ReactiveIdentityUseCase identity;
    private final ReactiveStringRedisTemplate redis;
    private final String prefix;
    private final int limit;
    private final boolean distributed;
    private final RateLimiter local;

    public ReactiveRoutes(Validator validator, ReactiveIdentityUseCase identity, ReactiveStringRedisTemplate redis,
            @Value("${melonhub.cache.prefix:melonhub:}") String prefix, GlobalRateLimiter global,
            @Value("${melonhub.rate-limit.login-per-minute:10}") int limit) {
        this.validator = validator;
        this.identity = identity;
        this.redis = redis;
        this.prefix = prefix;
        this.limit = limit;
        distributed = global.enabled();
        local = new RateLimiter(limit / 60.0, limit);
    }

    @Bean(destroyMethod = "disposeNow")
    DisposableServer identityServer(@Value("${melonhub.fullpower.port:8082}") int port,
            @Value("${server.address:127.0.0.1}") String address) {
        RouterFunction<ServerResponse> router = RouterFunctions.route()
                .POST("/auth/login", this::handle)
                .GET("/auth/me", this::handle)
                .GET("/auth/permissions/{permission}", this::handle)
                .GET("/auth/api-permissions", this::handle)
                .GET("/auth/api-permissions/{operationId}", this::handle)
                .build();
        return HttpServer.create().host(address).port(port).handle(new ReactorHttpHandlerAdapter(RouterFunctions.toHttpHandler(router))).bindNow();
    }

    private Mono<ServerResponse> handle(ServerRequest request) {
        long start = System.nanoTime();
        String id = Authorizer.requestId(request.headers().firstHeader("X-Request-Id"));
        String route = request.attribute(RouterFunctions.MATCHING_PATTERN_ATTRIBUTE).orElseThrow().toString();
        return Mono.defer(() -> {
            Authorizer.path(request.uri().getRawPath());
            if (route.equals("/auth/login")) return login(request);
            return identity.read(request.headers().firstHeader("Authorization"),
                    request.headers().firstHeader("X-MelonHub-Application"), route,
                    request.pathVariables().values().stream().findFirst().orElse(""));
        }).flatMap(result -> response(HttpStatus.OK,id).bodyValue(result))
                .onErrorResume(error -> problem(error, id))
                .doOnNext(r -> log.info("HTTP requestId={} method={} route={} status={} durationMs={} thread={}",
                        id, request.method(), route, r.statusCode().value(), (System.nanoTime()-start)/1000000, Thread.currentThread().getName()))
                .contextWrite(ctx -> ctx.put("requestId",id).put("route",route));
    }

    private ServerResponse.BodyBuilder response(HttpStatus status, String id) {
        return ServerResponse.status(status).header("X-Request-Id", id).header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff");
    }

    private Mono<ServerResponse> problem(Throwable error, String id) {
        ApiException e;
        if (error instanceof ApiException api) e = api;
        else if (error instanceof ServerWebInputException || error instanceof DecodingException
                || error instanceof org.springframework.web.server.UnsupportedMediaTypeStatusException)
            e = ApiException.bad("请求格式无效");
        else {
            log.error("WebFlux requestId={} failure={}", id, error.getClass().getSimpleName());
            e = new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "服务暂时不可用");
        }
        var builder = response(e.status(),id);
        if (e.retryAfterSeconds() != null) builder.header("Retry-After",e.retryAfterSeconds().toString());
        return builder.bodyValue(Map.of("code",e.code(),"message",e.getMessage(),"requestId",id));
    }

    private Mono<Map<String,Object>> login(ServerRequest request) {
        String address = request.remoteAddress().map(a -> a.getAddress().getHostAddress()).orElse("unknown");
        String key = prefix+"rl:login:"+address+":"+System.currentTimeMillis()/60000;
        Mono<Boolean> fallback = Mono.fromSupplier(() -> local.tryAcquire(address));
        Mono<Boolean> allowed = limit <= 0 ? Mono.just(true) : distributed ? redis.execute(HIT, List.of(key)).single()
                .map(n -> n <= limit).onErrorResume(ex -> fallback) : fallback;
        return allowed.filter(Boolean::booleanValue).switchIfEmpty(Mono.error(ApiException.rateLimited("登录请求过于频繁")))
                .then(request.bodyToMono(Requests.IdentityLogin.class))
                .filter(c -> validator.validate(c).isEmpty())
                .switchIfEmpty(Mono.error(ApiException.bad("请求参数错误"))).flatMap(identity::login);
    }
}
