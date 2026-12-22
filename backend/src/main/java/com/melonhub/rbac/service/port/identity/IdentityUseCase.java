package com.melonhub.rbac.service.port.identity;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;

/**
 * 面向课程管理系统的统一身份认证、权限判定、组织架构与课程审计日志用例端口。
 */
public interface IdentityUseCase {

    long provisionUser(Requests.User body, String password, String actor);

    long createUser(Requests.UserCreate body, AdminPrincipal principal);

    void setUserPassword(long userId, String password, AdminPrincipal principal);

    /** 用户开通命令仅供服务内部使用，不记录凭据。 */
    record IdentityCommand(Requests.User user, String password, String actor) {
        @Override public String toString() { return "已隐藏开通信息"; }
    }
    record IdentityResult(long userId) {}
    default IdentityResult execute(IdentityCommand command) {
        return new IdentityResult(provisionUser(command.user(), command.password(), command.actor()));
    }
}
