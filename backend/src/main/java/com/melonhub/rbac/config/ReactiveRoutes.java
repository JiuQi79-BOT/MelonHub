package com.melonhub.rbac.config;

import static com.melonhub.rbac.config.ReactiveSecurityConfiguration.ME;
import static com.melonhub.rbac.config.ReactiveSecurityConfiguration.OPERATION;
import static com.melonhub.rbac.config.ReactiveSecurityConfiguration.OPERATIONS;
import static com.melonhub.rbac.config.ReactiveSecurityConfiguration.PERMISSION;

import com.melonhub.logging.LayerLoggingAspect;
import com.melonhub.rbac.service.port.common.Authorizer;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.security.web.server.WebFilterChainProxy;
import org.springframework.web.reactive.function.server.*;
import org.springframework.web.server.adapter.WebHttpHandlerBuilder;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

@Configuration(proxyBeanMethods = false)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveRoutes {
    /** 只在 FullPower 入口装配，记录完成状态和路由模板，不读取响应内容。 */
    @Bean
    LayerLoggingAspect.AsyncResult reactiveAuditResult() {
        return (value, request, route, completion) -> {
            if (!(value instanceof reactor.core.publisher.Mono<?> result)) return Optional.empty();
            return Optional.of(result.transformDeferredContextual((mono, context) -> mono
                    .doOnSuccess(response -> completion.complete(context.getOrDefault("requestId", request),
                            context.getOrDefault("route", route), statusError(response)))
                    .doOnError(error -> completion.complete(context.getOrDefault("requestId", request),
                            context.getOrDefault("route", route), error))));
        };
    }

    /** 函数式 HTTP 处理器已将异常转换为响应，保留失败状态而不采集响应体。 */
    private static Throwable statusError(Object response) {
        if (response instanceof ServerResponse http
                && http.statusCode().isError()) {
            return new com.melonhub.rbac.service.port.error.ApiException(org.springframework.http.HttpStatus.valueOf(
                    http.statusCode().value()), "HTTP_" + http.statusCode().value(), "");
        }
        return null;
    }

    @Bean(destroyMethod = "disposeNow")
    DisposableServer identityServer(@Value("${melonhub.fullpower.port:8082}") int port,
            @Value("${server.address:127.0.0.1}") String address,
            com.melonhub.rbac.controller.ReactiveIdentityHandler handler,
            WebFilterChainProxy identitySecurityFilter) {
        HandlerFunction<ServerResponse> entry = request -> {
            String id = Authorizer.requestId(request.headers().firstHeader("X-Request-Id"));
            String route = request.attribute(RouterFunctions.MATCHING_PATTERN_ATTRIBUTE).orElseThrow().toString();
            return handler.handle(request, id, route)
                    .contextWrite(ctx -> ctx.put("requestId",id).put("route",route));
        };
        RouterFunction<ServerResponse> router = RouterFunctions.route()
                .POST("/auth/login", entry)
                .GET(ME, entry)
                .GET(PERMISSION, entry)
                .GET(OPERATIONS, entry)
                .GET(OPERATION, entry)
                .build();
        ReactorHttpHandlerAdapter adapter = new ReactorHttpHandlerAdapter(
                WebHttpHandlerBuilder.webHandler(RouterFunctions.toWebHandler(router))
                        .filter(identitySecurityFilter).build());
        return HttpServer.create().host(address).port(port).handle(adapter).bindNow();
    }
}
