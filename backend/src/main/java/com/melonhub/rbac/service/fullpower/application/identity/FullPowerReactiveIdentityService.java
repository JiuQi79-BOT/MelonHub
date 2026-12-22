package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase;
import reactor.core.publisher.Mono;

/** 响应式事务由 R2DBC 的 TransactionalOperator 控制。 */
@org.springframework.stereotype.Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerReactiveIdentityService implements ReactiveIdentityUseCase {
    private final ReactiveIdentityCatalogService catalog;

    public FullPowerReactiveIdentityService(ReactiveIdentityCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override public Mono<IdentityResult> login(LoginCommand command) {
        return catalog.login(command);
    }

    @Override public Mono<AuthenticatedIdentity> authenticate(String authorization, String application) {
        return catalog.authenticate(authorization, application);
    }

    @Override public IdentityResult read(AuthenticatedIdentity identity, String route, String code) {
        return catalog.read(identity, route, code);
    }
}
