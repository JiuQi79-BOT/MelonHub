package com.melonhub.rbac.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "global_role_permissions")
@IdClass(PermissionLink.Key.class)
@lombok.Getter
public class PermissionLink {
    @lombok.Data
    public static class Key implements java.io.Serializable {
        private Long roleId;
        private Long permissionId;
    }

    @Id @Column(name="role_id") private Long roleId;
    @Id @Column(name="permission_id") private Long permissionId;
    @lombok.Setter private String signature;
}
