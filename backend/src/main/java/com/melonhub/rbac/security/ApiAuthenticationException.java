package com.melonhub.rbac.security;

import com.melonhub.rbac.service.port.error.ApiException;
import org.springframework.security.core.AuthenticationException;

/** 保留现有 API 错误状态、错误码和重试信息的 Spring Security 认证异常。 */
final class ApiAuthenticationException extends AuthenticationException {
    private final ApiException failure;

    ApiAuthenticationException(ApiException failure) {
        super(failure.getMessage(), failure);
        this.failure = failure;
    }

    ApiException failure() {
        return failure;
    }
}
