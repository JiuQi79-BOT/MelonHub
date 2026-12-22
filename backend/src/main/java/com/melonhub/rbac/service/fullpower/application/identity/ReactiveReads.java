package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.service.port.identity.IdentityGateway;
import org.springframework.cache.annotation.Cacheable;
import reactor.core.publisher.Mono;

@org.springframework.stereotype.Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class ReactiveReads {
    private final IdentityGateway gateway;
    public ReactiveReads(IdentityGateway gateway) { this.gateway = gateway; }

    @Cacheable(cacheNames = "rxIdentity", cacheManager = "reactiveCacheManager",
            key = "#p0 + ':' + #p2 + ':global'", sync = true)
    public Mono<IdentityGateway.View> view(String hash, String primary, String application, String subject) {
        return gateway.view(hash, primary, application, subject);
    }
}
