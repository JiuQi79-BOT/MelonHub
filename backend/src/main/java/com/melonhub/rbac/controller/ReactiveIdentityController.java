package com.melonhub.rbac.controller;

import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** FullPower 响应式身份查询入口，用于高频接口基准和契约对照。 */
@RestController
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveIdentityController {
    private final ReactiveIdentityUseCase identity;

    public ReactiveIdentityController(ReactiveIdentityUseCase identity) {
        this.identity = identity;
    }

    @GetMapping(value = "/auth/reactive/me", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<java.util.Map<String, Object>> currentUser(@RequestHeader("Authorization") String authorization) {
        return identity.currentUser(authorization);
    }
}
