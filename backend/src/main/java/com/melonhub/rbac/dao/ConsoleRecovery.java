package com.melonhub.rbac.dao;

import com.melonhub.rbac.entity.AuthorizationConfiguration;
import com.melonhub.rbac.entity.ConsoleOperatorScope;
import com.melonhub.rbac.entity.GlobalRole;
import com.melonhub.rbac.entity.GlobalRoleGrant;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.error.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import java.util.List;

/** Shared by all strategies. A temporary or disabled account cannot be the console recovery path. */
final class ConsoleRecovery {
    private ConsoleRecovery() {}

    static void protectGrant(EntityManager em, GlobalRoleGrant grant) {
        GlobalRole role = em.find(GlobalRole.class, grant.roleId());
        if (role != null && ConsoleIdentityUseCase.RECOVERY_ROLE.equals(role.code())) {
            protectUser(em, grant.userId());
        }
    }

    static void protectUser(EntityManager em, long user) {
        // Same serialization point as role writes. COMMIT reads the old term before a managed grant is flushed.
        em.find(AuthorizationConfiguration.class, 1, LockModeType.PESSIMISTIC_WRITE);
        List<Long> permanent = em.createQuery("""
                select g.userId from GlobalRoleGrant g
                join GlobalRole r on r.id = g.roleId
                join ConsoleOperatorScope s on s.userId = g.userId
                join IdentityCredential c on c.userId = g.userId
                join User u on u.id = g.userId
                where r.code = :role and r.enabled = true and u.enabled = true
                  and s.scopeKind = :platform and g.expiresAt is null
                order by g.userId
                """, Long.class)
                .setParameter("role", ConsoleIdentityUseCase.RECOVERY_ROLE)
                .setParameter("platform", ConsoleOperatorScope.Kind.PLATFORM)
                .setFlushMode(FlushModeType.COMMIT)
                .setLockMode(LockModeType.PESSIMISTIC_READ)
                .getResultList();
        if (permanent.size() == 1 && permanent.get(0) == user) {
            throw ApiException.conflict("请先为另一位启用且有登录凭据的用户长期授予平台超级管理员，并配置平台范围");
        }
    }
}
