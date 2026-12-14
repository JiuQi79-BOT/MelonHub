package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 应用审计读取的部门数据范围，独立于组织成员关系和应用功能授权。 */
@Entity
@Table(name = "application_audit_departments")
public class ApplicationAuditDepartment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long userId;
    private long applicationId;
    private long departmentId;

    protected ApplicationAuditDepartment() {}

    public ApplicationAuditDepartment(long userId, long applicationId, long departmentId) {
        this.userId = userId;
        this.applicationId = applicationId;
        this.departmentId = departmentId;
    }

    public long departmentId() {
        return departmentId;
    }
}
