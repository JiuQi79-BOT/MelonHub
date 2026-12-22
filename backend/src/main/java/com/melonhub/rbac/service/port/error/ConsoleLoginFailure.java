package com.melonhub.rbac.service.port.error;

import org.springframework.http.HttpStatus;

/** 只对已计数的凭据失败提交失败次数。其他登录异常仍然回滚。 */
public final class ConsoleLoginFailure extends ApiException {
    public ConsoleLoginFailure(ApiException reason) {
        super(reason.status(), reason.code(), reason.getMessage());
    }

    public static ConsoleLoginFailure locked() {
        return new ConsoleLoginFailure(new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "连续登录失败，账号已临时锁定，请稍后重试"));
    }
}
