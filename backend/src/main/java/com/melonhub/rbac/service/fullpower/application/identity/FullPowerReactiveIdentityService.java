package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.service.fullpower.domain.gateway.IdentityGateway;
import com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/** FullPower 高频身份查询，使用 R2DBC 读取 MySQL 并返回与 MVC 契约一致的字段。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerReactiveIdentityService implements ReactiveIdentityUseCase {
    private final IdentityGateway gateway;

    public FullPowerReactiveIdentityService(IdentityGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public Mono<Map<String, Object>> currentUser(String authorization) {
        return gateway.currentUser(authorization);
    }
}
