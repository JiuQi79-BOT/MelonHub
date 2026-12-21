package com.melonhub.rbac.service.fullpower.domain.gateway;

import java.time.Instant;
import java.util.List;
import reactor.core.publisher.Mono;

/** 响应式身份网关，使用同一 MySQL 事务快照读取授权图。 */
public interface IdentityGateway {
    record Credential(long id, String username, String hash) {}
    record View(String subject, String name, List<String> roles, List<String> permissions,
                List<String> operations, Instant expiresAt) {}
    Mono<Credential> credential(String username);
    Mono<Void> create(Credential verified, String hash, String audience, Instant expiry);
    Mono<View> view(String hash, String primary, String application, String subject, boolean legacy);
    Mono<Void> requireLogin(long userId, String application);
}
