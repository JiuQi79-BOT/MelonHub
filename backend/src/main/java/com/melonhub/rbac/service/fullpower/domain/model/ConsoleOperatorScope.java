package com.melonhub.rbac.service.fullpower.domain.model;

import java.util.Set;

@lombok.AllArgsConstructor
@lombok.Getter
public final class ConsoleOperatorScope {
    public enum Kind { PLATFORM, DEPARTMENT, APPLICATION }

    private long userId;
    private Kind scopeKind;
    private Long departmentId;
    private Long applicationId;
    private Set<Long> departmentIds;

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
