package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.JoinColumn;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "console_operator_scopes")
@lombok.Getter
public class ConsoleOperatorScope {
    public enum Kind { PLATFORM, DEPARTMENT, APPLICATION }

    @Id private long userId;
    @Enumerated(EnumType.STRING) private Kind scopeKind;
    private Long departmentId;
    private Long applicationId;
    // V26 的主部门仍在原表。单部门、平台和应用范围均无附加记录。
    @ElementCollection
    @CollectionTable(name = "console_scope_extra_departments", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "department_id", nullable = false)
    private Set<Long> extraDepartments = new HashSet<>();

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
        this(userId, Kind.DEPARTMENT, departments.stream().min(Long::compareTo).orElseThrow(), null, departments);
    }

    public ConsoleOperatorScope(long userId, Kind kind, Long departmentId, Long applicationId, Set<Long> departments) {
        this(userId, kind, departmentId, applicationId);
        if (kind == Kind.DEPARTMENT && departments != null) {
            extraDepartments.addAll(departments);
            extraDepartments.remove(departmentId);
        }
    }

    public Set<Long> getDepartmentIds() { return departmentIds(); }

    public Set<Long> departmentIds() {
        if (scopeKind != Kind.DEPARTMENT || departmentId == null) return Set.of();
        Set<Long> ids = new HashSet<>(extraDepartments);
        ids.add(departmentId);
        return Set.copyOf(ids);
    }
}
