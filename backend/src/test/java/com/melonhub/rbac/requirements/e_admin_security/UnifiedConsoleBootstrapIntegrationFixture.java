package com.melonhub.rbac.requirements.e_admin_security;

import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.config.UnifiedConsoleBootstrap;
import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 核对新统一管理员可用之后才结束旧管理员会话。所有身份数据在测试事务中回滚。 */
abstract class UnifiedConsoleBootstrapIntegrationFixture extends SecurityIntegrationSupport {
    @Autowired IdentityDao identity;
    @Autowired AuthorizationDao authorizations;
    @Autowired IdentityUseCase credentials;
    @Autowired AuthorizationUseCase grants;
    @Autowired ConsoleIdentityUseCase console;
    @Autowired PasswordEncoder passwords;
    @Autowired RbacDao users;

    UnifiedConsoleBootstrap bootstrapFor(String username, String password) {
        return new UnifiedConsoleBootstrap(username, password, identity, authorizations, grants, console, r, passwords, authDao, users);
    }

    @org.springframework.beans.factory.annotation.Autowired com.melonhub.rbac.dao.AuthorizationDao authorizationDao;
}
