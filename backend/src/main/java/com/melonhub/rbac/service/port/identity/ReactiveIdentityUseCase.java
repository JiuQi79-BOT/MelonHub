package com.melonhub.rbac.service.port.identity;

import java.util.Map;
import reactor.core.publisher.Mono;

/** FullPower 高频统一身份查询的响应式端口。 */
public interface ReactiveIdentityUseCase {
    Mono<Map<String, Object>> currentUser(String authorization);
}
