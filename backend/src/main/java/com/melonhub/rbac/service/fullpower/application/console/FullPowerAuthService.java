package com.melonhub.rbac.service.fullpower.application.console;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.security.ApplicationCaller;
import com.melonhub.rbac.service.fullpower.domain.model.AdminCredentialAccount;
import com.melonhub.rbac.service.fullpower.domain.model.AdminHierarchy;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：管理员登录认证、会话与 MFA 管理、API Key 校验以及管理员层级树维护。
 * 所有登录状态机由 {@link AdminCredentialAccount} 决策，层级树不变量由 {@link AdminHierarchy} 聚合根守护。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerAuthService implements AuthUseCase, ApplicationRunner {
    private final AuthCatalogService catalog;

    public FullPowerAuthService(AuthCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    public void run(ApplicationArguments args) {
        catalog.run(args);
    }

    @Override
    public Map<String, Object> login(Requests.Login input) {
        return catalog.login(input);
    }

    @Override
    public AdminPrincipal admin(String authorization) {
        return catalog.admin(authorization);
    }

    @Override
    public String sessionHash(String authorization) {
        return catalog.sessionHash(authorization);
    }

    @Override
    public void logout(AdminPrincipal principal, String authorization) {
        catalog.logout(principal, authorization);
    }

    @Override
    @Transactional
    public void changePassword(AdminPrincipal principal, String authorization, Requests.PasswordChange input) {
        catalog.changePassword(principal, authorization, input);
    }

    @Override
    public Map<String, Object> setupMfa(AdminPrincipal principal) {
        return catalog.setupMfa(principal);
    }

    @Override
    @Transactional
    public void confirmMfa(AdminPrincipal principal, String code) {
        catalog.confirmMfa(principal, code);
    }

    @Override
    @Transactional
    public void disableMfa(AdminPrincipal principal, Requests.MfaDisable input) {
        catalog.disableMfa(principal, input);
    }

    @Override
    @Transactional
    public void resetMfa(long id, AdminPrincipal actor) {
        catalog.resetMfa(id, actor);
    }

    @Override
    public Map<String, Object> me(AdminPrincipal principal) {
        return catalog.me(principal);
    }

    @Override
    public ApplicationCaller application(String key) {
        return catalog.application(key);
    }

    @Override
    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void flushKeyUsage() {
        catalog.flushKeyUsage();
    }

    @Override
    public int purgeSessions() {
        return catalog.purgeSessions();
    }

    @Override
    public AdminPrincipal principal(String username) {
        return catalog.principal(username);
    }

    @Override
    public List<Map<String, Object>> accounts(AdminPrincipal actor) {
        return catalog.accounts(actor);
    }

    @Override
    @Transactional
    public long createAccount(Requests.Account input, AdminPrincipal actor) {
        return catalog.createAccount(input, actor);
    }

    @Override
    @Transactional
    public void updateAccount(long id, Requests.AccountUpdate input, AdminPrincipal actor) {
        catalog.updateAccount(id, input, actor);
    }

    @Override
    @Transactional
    public void resetPassword(long id, Requests.PasswordReset input, AdminPrincipal actor) {
        catalog.resetPassword(id, input, actor);
    }

    @Override
    @Transactional
    public void unlock(long id, AdminPrincipal actor) {
        catalog.unlock(id, actor);
    }

    @Override
    @Transactional
    public void deleteAccount(long id, AdminPrincipal actor) {
        catalog.deleteAccount(id, actor);
    }

    @Override
    public void lockTree() {
        catalog.lockTree();
    }

    @Override
    public void requireConsistentWithRole(String role, Set<String> functions) {
        catalog.requireConsistentWithRole(role, functions);
    }

}
