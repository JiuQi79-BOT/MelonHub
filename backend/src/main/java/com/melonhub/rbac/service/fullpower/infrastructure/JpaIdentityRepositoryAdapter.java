package com.melonhub.rbac.service.fullpower.infrastructure;

import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.service.fullpower.domain.repository.IdentityRepositoryPort;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** DDD 基础设施适配器：将 {@link IdentityRepositoryPort} 桥接到 {@link IdentityDao}。 */
@Component
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class JpaIdentityRepositoryAdapter implements IdentityRepositoryPort {
    private final IdentityDao dao;

    public JpaIdentityRepositoryAdapter(IdentityDao dao) {
        this.dao = dao;
    }

    @Override
    public Optional<IdentityRepositoryPort.IdentityUser> findUserByExternalId(String externalId) {
        return dao.userByExternalId(externalId).map(u -> new IdentityRepositoryPort.IdentityUser(
                u.id(), u.externalId(), u.name()));
    }

    @Override public void upsertCredential(long userId, String username, String passwordHash) { dao.upsertCredential(userId, username, passwordHash); }
    @Override public void renameCredential(long userId, String newUsername) { dao.renameCredential(userId, newUsername); }
    @Override public int revokeUserSessions(long userId) { return dao.revokeUserSessions(userId); }

}
