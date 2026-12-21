package com.melonhub.rbac.service.fullpower.domain.gateway;

/** 响应式身份查询的基础设施边界。 */
public interface IdentityGateway {
    reactor.core.publisher.Mono<java.util.Map<String, Object>> currentUser(String authorization);
}
