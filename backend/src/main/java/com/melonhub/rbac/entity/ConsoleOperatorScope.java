package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.Set;

@Entity
@Table(name = "console_operator_scopes")
@lombok.AllArgsConstructor
@lombok.Getter
public class ConsoleOperatorScope {
    public enum Kind { PLATFORM, DEPARTMENT, APPLICATION }

    @Id private long userId;
    @Enumerated(EnumType.STRING) private Kind scopeKind;
    private Long departmentId;
    private Long applicationId;
    @Transient private Set<Long> departmentIds;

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

    public ConsoleOperatorScope(long userId, Set<Long> departments) {
        this(userId, Kind.DEPARTMENT, departments.stream().min(Long::compareTo).orElseThrow(), null);
        this.departmentIds = Set.copyOf(departments);
    }

    public Set<Long> departmentIds() {
        if (departmentIds != null) return departmentIds;
        return departmentId == null ? Set.of() : Set.of(departmentId);
    }
}
