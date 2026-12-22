package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.config.UnifiedConsoleBootstrap;
import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 核对新统一管理员可用之后才结束旧管理员会话。所有身份数据在测试事务中回滚。 */
abstract class UnifiedConsoleBootstrapIntegrationFixture extends SecurityIntegrationSupport {
    protected static final List<String> RECOVERY_LOSS_MUTATIONS = List.of("scope", "expiry", "disable", "delete", "revoke");

    static List<String> recoveryLossMutations() {
        return RECOVERY_LOSS_MUTATIONS;
    }

    @Autowired IdentityDao identity;
    @Autowired AuthorizationDao authorizations;
    @Autowired IdentityUseCase credentials;
    @Autowired AuthorizationUseCase grants;
    @Autowired ConsoleIdentityUseCase console;
    @Autowired PasswordEncoder passwords;
    @Autowired RbacDao users;

    protected UnifiedConsoleBootstrap bootstrapFor(String username, String password) {
        return new UnifiedConsoleBootstrap(username, password, identity, authorizations, grants, console, r, passwords, authDao, users);
    }

    @org.springframework.beans.factory.annotation.Autowired protected com.melonhub.rbac.dao.AuthorizationDao authorizationDao;
}
