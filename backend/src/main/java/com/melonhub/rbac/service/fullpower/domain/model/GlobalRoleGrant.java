package com.melonhub.rbac.service.fullpower.domain.model;

import java.time.Instant;
import java.util.UUID;

@lombok.AllArgsConstructor
@lombok.Getter
public final class GlobalRoleGrant {
    @lombok.Setter private Long id;
    private long userId;
    private long roleId;
    private String grantId;
    private String grantedBy;
    private Instant expiresAt;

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
