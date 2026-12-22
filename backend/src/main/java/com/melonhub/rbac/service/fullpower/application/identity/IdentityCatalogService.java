package com.melonhub.rbac.service.fullpower.application.identity;


import com.melonhub.rbac.service.fullpower.application.common.FullPowerBoundary;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.fullpower.domain.repository.IdentityRepositoryPort;
import com.melonhub.rbac.service.fullpower.domain.gateway.PlatformGatewayPorts.CryptoGateway;
import com.melonhub.rbac.service.fullpower.domain.value.DomainException;
import com.melonhub.rbac.service.fullpower.domain.value.PasswordPolicy;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * DDD 应用服务：课程管理系统统一身份认证、权限查询、组织查询与课程业务审计日志。
 */
@org.springframework.stereotype.Component
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class IdentityCatalogService {
    private final IdentityRepositoryPort repository;
    private final RbacUseCase rbacService;
    private final CryptoGateway crypto;

    public IdentityCatalogService(IdentityRepositoryPort repository,
            RbacUseCase rbacService,
            CryptoGateway crypto) {
        this.repository = repository;
        this.rbacService = rbacService;
        this.crypto = crypto;

    }

    public long provisionUser(Requests.User body, String password, String actor) {
        return FullPowerBoundary.execute(() -> {
            Long existingId = repository.findUserByExternalId(body.externalId())
                    .map(IdentityRepositoryPort.IdentityUser::id).orElse(null);
            long userId = rbacService.user(body, existingId, actor);
            savePassword(userId, body.externalId(), password, actor);
            return userId;
        });
    }

    public long createUser(Requests.UserCreate body, AdminPrincipal principal) {
        return FullPowerBoundary.execute(() -> {
            if (body.identityPassword() != null && !principal.canUse(AdminFunction.USER_CREDENTIALS)) {
                throw DomainException.forbidden("当前账号没有管理用户登录凭据功能");
            }
            long userId = rbacService.user(body.profile(), null, principal.actor(), principal.visibleDepartments());
            if (body.identityPassword() != null) {
                savePassword(userId, body.externalId(), body.identityPassword(), principal.actor());
            }
            return userId;
        });
    }

    public void setUserPassword(long userId, String password, AdminPrincipal principal) {
        FullPowerBoundary.run(() -> {
            String username = rbacService.lockOwnedUser(userId, principal.visibleDepartments());
            savePassword(userId, username, password, principal.actor());
        });
    }

    private void savePassword(long userId, String username, String password, String actor) {
        PasswordPolicy.validateIdentityPassword(password);
        repository.upsertCredential(userId, username, crypto.encodeIdentityPassword(password));
        repository.revokeUserSessions(userId);
        rbacService.audit(actor, "USER_IDENTITY_PASSWORD_SET", username, null, null, "统一身份会话已结束");
    }

}
