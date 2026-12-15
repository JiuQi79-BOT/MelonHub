package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "global_role_grants")
public class GlobalRoleGrant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private long userId;
    private long roleId;
    private String grantId;
    private String grantedBy;
    private Instant expiresAt;

    protected GlobalRoleGrant() {}

    public GlobalRoleGrant(long userId, long roleId) {
        this.userId = userId;
        this.roleId = roleId;
    }

    public void grant(String grantedBy, Instant expiresAt) {
        this.grantId = UUID.randomUUID().toString();
        this.grantedBy = grantedBy;
        this.expiresAt = expiresAt;
    }

    public Long id() { return id; }
    public long userId() { return userId; }
    public long roleId() { return roleId; }
    public String grantId() { return grantId; }
    public String grantedBy() { return grantedBy; }
    public Instant expiresAt() { return expiresAt; }
}
