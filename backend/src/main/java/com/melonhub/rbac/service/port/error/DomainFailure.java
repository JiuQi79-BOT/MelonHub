package com.melonhub.rbac.service.port.error;

/** 领域错误契约。只携带语义类别和业务码，由 HTTP 适配器决定状态码。 */
public abstract class DomainFailure extends RuntimeException {
    public enum Kind {
        BAD_REQUEST,
        UNAUTHORIZED,
        FORBIDDEN,
        NOT_FOUND,
        CONFLICT,
        BUSY
    }

    private final Kind kind;
    private final String code;

    protected DomainFailure(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
    }

    public Kind kind() { return kind; }

    public String code() { return code; }
}
