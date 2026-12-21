package com.melonhub.rbac.config;


import com.melonhub.rbac.service.port.common.Authorizer;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.web.reactive.function.server.*;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

@Configuration(proxyBeanMethods = false)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveRoutes {
    @Bean(destroyMethod = "disposeNow")
    DisposableServer identityServer(@Value("${melonhub.fullpower.port:8082}") int port,
            @Value("${server.address:127.0.0.1}") String address,
            com.melonhub.rbac.controller.ReactiveIdentityHandler handler) {
        HandlerFunction<ServerResponse> entry = request -> {
            String id = Authorizer.requestId(request.headers().firstHeader("X-Request-Id"));
            String route = request.attribute(RouterFunctions.MATCHING_PATTERN_ATTRIBUTE).orElseThrow().toString();
            return handler.handle(request, id, route)
                    .contextWrite(ctx -> ctx.put("requestId",id).put("route",route));
        };
        RouterFunction<ServerResponse> router = RouterFunctions.route()
                .POST("/auth/login", entry)
                .GET("/auth/me", entry)
                .GET("/auth/permissions/{permission}", entry)
                .GET("/auth/api-permissions", entry)
                .GET("/auth/api-permissions/{operationId}", entry)
                .build();
        return HttpServer.create().host(address).port(port).handle(new ReactorHttpHandlerAdapter(RouterFunctions.toHttpHandler(router))).bindNow();
    }
}
