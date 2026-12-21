package com.melonhub.rbac.security.integrity;

import com.melonhub.rbac.entity.*;
import jakarta.persistence.*;
import org.springframework.stereotype.Component;

/** 写入前封装业务列，包含生成的主键。查询投影同时装载用户或授予实体触发验签。 */
@Component
@lombok.RequiredArgsConstructor
public class SignedRows {
    private final RecordProtection protection;

    @PrePersist
    @PreUpdate
    public void beforeWrite(Object row) {
        if (row instanceof User u) {
            u.setNameIndex(protection.index(u.getName()));
            if (u.getId() != null) u.setSignature(protection.sign("users", u.getId(), fields(u)));
        } else if (row instanceof GlobalRoleGrant g && g.id() != null) {
            g.signature(protection.sign("grants", g.id(), fields(g)));
        } else if (row instanceof UserRole grant) {
            // 隔离域表使用 TIMESTAMP(0)，写入前统一精度，避免数据库四舍五入。
            if (grant.getExpiresAt() != null) grant.setExpiresAt(grant.getExpiresAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
            grant.setGrantedAt(grant.getGrantedAt().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
            grant.setSignature(protection.sign("domain-grant", grant.getId().getUserId(), fields(grant)));
        } else if (row instanceof RolePermission link) {
            link.setSignature(protection.sign("domain-permission", link.getId().getRoleId(), fields(link)));
        } else if (row instanceof RbacConstraint c && c.id() != null) {
            c.signature(protection.sign("constraints", c.id(), fields(c)));
        }
    }

    @PostLoad
    public void verify(Object row) {
        if (row instanceof User u) protection.verify(u.getSignature(), "users", u.getId(), fields(u));
        if (row instanceof GlobalRoleGrant g) protection.verify(g.signature(), "grants", g.id(), fields(g));
        if (row instanceof UserRole grant) protection.verify(grant.getSignature(), "domain-grant", grant.getId().getUserId(), fields(grant));
        if (row instanceof RolePermission link) protection.verify(link.getSignature(), "domain-permission", link.getId().getRoleId(), fields(link));
        if (row instanceof RbacConstraint c) protection.verify(c.signature(), "constraints", c.id(), fields(c));
    }

    private Object[] fields(User u) {
        return new Object[] { u.getName(), u.getExternalId(), u.getEmail(), u.getPosition(), u.getTelephone(),
                u.isEnabled(), u.getActiveDepartment() == null ? null : u.getActiveDepartment().getId(),
                u.getContextVersion(), u.getCreatedAt(), u.getNameIndex() };
    }

    private Object[] fields(GlobalRoleGrant g) {
        return new Object[] { g.userId(), g.roleId(), g.grantId(), g.grantedBy(), g.expiresAt() };
    }

    private Object[] fields(RbacConstraint c) {
        return new Object[] { c.scope().name(), c.type().toString(), c.params(), c.enabled() };
    }

    private Object[] fields(UserRole grant) {
        return new Object[] { grant.getId().getRoleId(), grant.getDepartmentId(), grant.getApplicationId(),
                grant.getExpiresAt(), grant.getGrantedBy(), grant.getGrantedAt(), grant.getGrantId() };
    }

    private Object[] fields(RolePermission link) {
        return new Object[] { link.getId().getPermissionId(), link.getDepartmentId(), link.getApplicationId() };
    }
}
