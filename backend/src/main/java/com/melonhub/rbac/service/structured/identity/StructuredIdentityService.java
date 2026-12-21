package com.melonhub.rbac.service.structured.identity;

import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.AdminPrincipal;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 统一身份认证与课程系统权限查询应用服务。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredIdentityService implements IdentityUseCase {

    private final IdentityDao identityDao;
    private final RbacUseCase rbacService;
    private final PasswordEncoder passwordEncoder;

    /**
     * 创建统一身份服务。
     *
     * @param identityDao 统一身份持久化端口
     * @param rbacService RBAC 授权服务
     * @param passwordEncoder 密码编码器
     * @param tokenService JWT 服务
     */
    public StructuredIdentityService(IdentityDao identityDao,
            RbacUseCase rbacService,
            PasswordEncoder passwordEncoder) {
        this.identityDao = identityDao;
        this.rbacService = rbacService;
        this.passwordEncoder = passwordEncoder;

    }

    /**
     * 创建或更新一个可登录的统一身份用户。
     *
     * @param body 用户资料
     * @param actor 操作人
     * @return 用户主键
     */
    @Transactional
    public long provisionUser(Requests.User body, String password, String actor) {
        Long existingId = identityDao.userByExternalId(body.externalId()).map(IdentityDao.UserRow::id).orElse(null);
        long userId = rbacService.user(body, existingId, actor);
        savePassword(userId, body.externalId(), password, actor);
        return userId;
    }

    @Transactional
    public long createUser(Requests.UserCreate body, AdminPrincipal principal) {
        if (body.identityPassword() != null && !principal.canUse(AdminFunction.USER_CREDENTIALS)) {
            throw ApiException.forbidden("当前账号没有管理用户登录凭据功能");
        }
        long userId = rbacService.user(body.profile(), null, principal.actor(), principal.visibleDepartments());
        if (body.identityPassword() != null) {
            savePassword(userId, body.externalId(), body.identityPassword(), principal.actor());
        }
        return userId;
    }

    @Transactional
    public void setUserPassword(long userId, String password, AdminPrincipal principal) {
        String username = rbacService.lockOwnedUser(userId, principal.visibleDepartments());
        savePassword(userId, username, password, principal.actor());
    }

    private void savePassword(long userId, String username, String password, String actor) {
        if (password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.bad("统一身份密码不能为空，且 UTF-8 长度不能超过 72 字节");
        }
        identityDao.upsertCredential(userId, username, passwordEncoder.encode(password));
        identityDao.revokeUserSessions(userId);
        rbacService.audit(actor, "USER_IDENTITY_PASSWORD_SET", username, null, null, "统一身份会话已结束");
    }

}
