package com.melonhub.rbac.service.ddd.application.console;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.error.ConsoleLoginFailure;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddConsoleIdentityService implements ConsoleIdentityUseCase {
    private final DddConsoleIdentityCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddConsoleIdentityService(DddConsoleIdentityCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    @Transactional(noRollbackFor = ConsoleLoginFailure.class)
    public Session login(String username, String password, String mfaCode) {
        return catalog.login(username, password, mfaCode);
    }

    @Override
    public Principal principal(String header) {
        return catalog.principal(header);
    }

    @Override
    public AdminPrincipal operator(String header) {
        return catalog.operator(header);
    }

    @Override
    public Profile profile(String header) {
        return catalog.profile(header);
    }

    @Override
    @Transactional
    public void logout(String header) {
        catalog.logout(header);
    }

    @Override
    @Transactional
    public void changePassword(String header, Requests.PasswordChange input) {
        catalog.changePassword(header, input);
    }

    @Override
    @Transactional
    public java.util.Map<String, Object> setupMfa(String header) {
        return catalog.setupMfa(header);
    }

    @Override
    @Transactional
    public void confirmMfa(String header, String code) {
        catalog.confirmMfa(header, code);
    }

    @Override
    @Transactional
    public void disableMfa(String header, Requests.MfaDisable input) {
        catalog.disableMfa(header, input);
    }
}
