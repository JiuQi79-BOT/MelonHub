package com.melonhub.rbac.service.fullpower.application.identity;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：课程管理系统统一身份认证、权限查询、组织查询与课程业务审计日志。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerIdentityService implements IdentityUseCase {
    private final IdentityCatalogService catalog;

    public FullPowerIdentityService(IdentityCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public long provisionUser(Requests.User body, String password, String actor) {
        return catalog.provisionUser(body, password, actor);
    }

    @Override
    @Transactional
    public long createUser(Requests.UserCreate body, AdminPrincipal principal) {
        return catalog.createUser(body, principal);
    }

    @Override
    @Transactional
    public void setUserPassword(long userId, String password, AdminPrincipal principal) {
        catalog.setUserPassword(userId, password, principal);
    }

}
