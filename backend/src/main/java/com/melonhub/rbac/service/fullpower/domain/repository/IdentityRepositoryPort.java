package com.melonhub.rbac.service.fullpower.domain.repository;

import java.util.Optional;

/**
 * 统一身份认证与课程联调限界上下文的领域仓储端口。
 */
public interface IdentityRepositoryPort {

    Optional<IdentityRepositoryPort.IdentityUser> findUserByExternalId(String externalId);

    void upsertCredential(long userId, String username, String passwordHash);

    void renameCredential(long userId, String newUsername);

    int revokeUserSessions(long userId);

    record IdentityUser(long id, String externalId, String name) {}
}
