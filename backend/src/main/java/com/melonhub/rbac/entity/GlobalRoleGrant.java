package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import java.time.Instant;
import java.util.UUID;

@Entity
@jakarta.persistence.EntityListeners(com.melonhub.rbac.security.integrity.SignedRows.class)
@Table(name = "global_role_grants")
@lombok.AllArgsConstructor
@lombok.Getter
public class GlobalRoleGrant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private long userId;
    private long roleId;
    private String grantId;
    private String grantedBy;
    private Instant expiresAt;
    @Column(length = 128)
    private String signature;

    protected GlobalRoleGrant() {}

    public GlobalRoleGrant(long userId, long roleId) {
        this.userId = userId;
        this.roleId = roleId;
    }

    public void grant(String grantedBy, Instant expiresAt) {
        this.grantId = UUID.randomUUID().toString();
        this.grantedBy = grantedBy;
        this.expiresAt = expiresAt == null ? null : expiresAt.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    public Long id() { return id; }
    public long userId() { return userId; }
    public long roleId() { return roleId; }
    public String grantId() { return grantId; }
    public String grantedBy() { return grantedBy; }
    public Instant expiresAt() { return expiresAt; }
    public String signature() { return signature; }
    public void signature(String signature) { this.signature = signature; }
}
