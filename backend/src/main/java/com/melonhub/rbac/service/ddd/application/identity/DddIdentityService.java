package com.melonhub.rbac.service.ddd.application.identity;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddIdentityService implements IdentityUseCase {
    private final DddIdentityCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddIdentityService(DddIdentityCatalog catalog) {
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
