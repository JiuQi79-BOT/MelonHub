package com.melonhub.rbac.service.fullpower.domain.value;

import com.melonhub.rbac.service.port.error.DomainFailure;

/** 本策略的业务错误。错误类别沿用公共契约，领域对象无需依赖 HTTP。 */
public final class DomainException extends DomainFailure {
    public DomainException(Kind kind, String code, String message) {
        super(kind, code, message);
    }

    public static DomainException bad(String message) {
        return new DomainException(Kind.BAD_REQUEST, "INVALID_REQUEST", message);
    }

    public static DomainException bad(String code, String message) {
        return new DomainException(Kind.BAD_REQUEST, code, message);
    }

    public static DomainException unauthorized() {
        return new DomainException(Kind.UNAUTHORIZED, "UNAUTHORIZED", "认证无效或已过期");
    }

    public static DomainException unauthorized(String code, String message) {
        return new DomainException(Kind.UNAUTHORIZED, code, message);
    }

    public static DomainException forbidden(String message) {
        return new DomainException(Kind.FORBIDDEN, "FORBIDDEN", message);
    }

    public static DomainException forbidden(String code, String message) {
        return new DomainException(Kind.FORBIDDEN, code, message);
    }

    public static DomainException missing(String message) {
        return new DomainException(Kind.NOT_FOUND, "NOT_FOUND", message);
    }

    public static DomainException conflict(String message) {
        return new DomainException(Kind.CONFLICT, "CONFLICT", message);
    }

    public static DomainException conflict(String code, String message) {
        return new DomainException(Kind.CONFLICT, code, message);
    }

    public static DomainException busy(String code, String message) {
        return new DomainException(Kind.BUSY, code, message);
    }
}
