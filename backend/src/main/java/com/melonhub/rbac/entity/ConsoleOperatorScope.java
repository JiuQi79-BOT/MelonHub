package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "console_operator_scopes")
public class ConsoleOperatorScope {
    public enum Kind { PLATFORM, DEPARTMENT, APPLICATION }

    @Id private long userId;
    @Enumerated(EnumType.STRING) private Kind scopeKind;
    private Long departmentId;
    private Long applicationId;

    protected ConsoleOperatorScope() {}

    public ConsoleOperatorScope(long userId, Kind scopeKind, Long departmentId, Long applicationId) {
        this.userId = userId;
        this.scopeKind = scopeKind;
        this.departmentId = departmentId;
        this.applicationId = applicationId;
    }

    public Kind kind() { return scopeKind; }
    public Long departmentId() { return departmentId; }
    public Long applicationId() { return applicationId; }
}
