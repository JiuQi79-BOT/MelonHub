package com.melonhub.rbac.config;

import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore.CredentialRow;

import com.melonhub.rbac.dao.AuthorizationStore;
import com.melonhub.rbac.dao.AuthDao;
import com.melonhub.rbac.service.port.identity.IdentitySessionStore;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 使用既有用户或专用配置一次性建立平台超级管理员的统一身份入口。 */
@Component
@Profile("!test")
@ConditionalOnProperty(prefix = "melonhub.identity", name = {"bootstrap-console-admin", "unified-console-enabled"}, havingValue = "true")
public class UnifiedConsoleBootstrap implements ApplicationRunner {
    private static final String ROLE_CODE = ConsoleIdentityUseCase.RECOVERY_ROLE;

    private final String username;
    private final String password;
    private final IdentitySessionStore identities;
    private final AuthorizationStore authorizationDao;
    private final AuthDao legacyAdmins;
    private final RbacDao users;
    private final AuthorizationUseCase authorization;
    private final ConsoleIdentityUseCase consoleIdentity;
    private final RbacUseCase rbac;
    private final PasswordEncoder passwords;

    public UnifiedConsoleBootstrap(@Value("${melonhub.admin-username}") String username,
                                   @Value("${melonhub.admin-password}") String password,
                                   IdentitySessionStore identities, AuthorizationStore authorizationDao,
                                   AuthorizationUseCase authorization, ConsoleIdentityUseCase consoleIdentity, RbacUseCase rbac,
                                   PasswordEncoder passwords, AuthDao legacyAdmins, RbacDao users) {
        this.username = username;
        this.password = password;
        this.identities = identities;
        this.authorizationDao = authorizationDao;
        this.legacyAdmins = legacyAdmins;
        this.users = users;
        this.authorization = authorization;
        this.consoleIdentity = consoleIdentity;
        this.rbac = rbac;
        this.passwords = passwords;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (username == null || !username.matches(Requests.USERNAME) || password == null || password.isBlank()
                || password.length() < 12
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Unified console bootstrap requires a valid administrator username and a password of at least 12 characters and at most 72 UTF-8 bytes");
        }
        CredentialRow credential = identities.credential(username).orElse(null);
        long userId;
        if (credential != null) {
            userId = credential.userId();
        } else {
            userId = identities.userByExternalId(username).map(IdentitySessionStore.UserRow::id)
                    .orElseGet(() -> rbac.user(new Requests.User(username, username, "", List.of()), null, "system"));
            identities.upsertCredential(userId, username, passwords.encode(password));
        }

        if (users.lockUsers(Set.of(userId)).isEmpty()) throw ApiException.missing("统一管理员用户不存在");
        authorizationDao.lockConfiguration();
        long console = authorizationDao.applicationId(ConsoleIdentityUseCase.APPLICATION_CODE)
                .orElseThrow(() -> ApiException.missing("MelonHub 控制台应用未登记"));
        com.melonhub.rbac.dto.AuthorizationContracts.Role role = authorization.roles().stream().filter(candidate -> ROLE_CODE.equals(candidate.code())).findFirst()
                .orElseThrow(() -> ApiException.missing("平台超级管理员角色未安装"));
        Set<Long> consolePermissionIds = authorization.permissions(console).stream().map(permission -> permission.id())
                .collect(Collectors.toSet());
        if (!role.enabled() || !role.parentIds().isEmpty() || !consolePermissionIds.containsAll(role.permissionIds())) {
            throw new IllegalStateException("Unified console administrator seed must be enabled and limited to the console");
        }
        if (authorization.grants(userId).stream().noneMatch(grant -> grant.roleId() == role.id() && grant.expiresAt() == null)) {
            authorization.grant(userId, role.id(), new GrantInput(null), "system");
        }
        if (authorizationDao.consoleScope(userId).filter(scope -> scope.kind().name().equals("PLATFORM")).isEmpty()) {
            authorization.saveConsoleScope(userId, new ConsoleScopeInput(ConsoleScopeKind.PLATFORM, null), "system");
        }
        if (!authorization.effectivePermissions(userId, console).loginAllowed()) {
            throw new IllegalStateException("Unified console administrator initialization did not grant console login");
        }
        com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.Session session = consoleIdentity.login(username, password, null);
        String bearer = "Bearer " + session.accessToken();
        AdminPrincipal operator = consoleIdentity.operator(bearer);
        if (!operator.allDepartments() || !operator.allApplications()
                || !java.util.Arrays.stream(AdminFunction.values()).filter(AdminFunction::unified).allMatch(operator::canUse)) {
            throw new IllegalStateException("Unified console administrator permissions or scope verification failed");
        }
        consoleIdentity.logout(bearer);
        if (legacyAdmins.retireLegacyAdministratorIdentities() > 0) {
            rbac.audit("system", "LEGACY_ADMIN_IDENTITIES_DISABLED", "MelonHub", null, console);
        }
    }
}
