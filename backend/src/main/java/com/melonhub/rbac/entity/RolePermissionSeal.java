package com.melonhub.rbac.entity;

import jakarta.persistence.*;

/** 角色权限全集的签名，能检测单行签名无法发现的物理删除。 */
@Entity
@Table(name = "role_permission_seals")
@lombok.Getter
@lombok.NoArgsConstructor
@lombok.AllArgsConstructor
public class RolePermissionSeal {
    @Id private Long roleId;
    private String signature;
}
