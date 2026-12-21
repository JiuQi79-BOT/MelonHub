package com.melonhub.rbac.service.port.identity;

import com.melonhub.rbac.dto.Requests;
import java.util.Map;
import reactor.core.publisher.Mono;

/** FullPower 的非阻塞身份契约。 */
public interface ReactiveIdentityUseCase {
    Mono<Map<String,Object>> login(Requests.IdentityLogin command);
    Mono<Map<String,Object>> read(String authorization, String application, String route, String code);
}
