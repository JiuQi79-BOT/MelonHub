package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;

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

    @lombok.Getter(lombok.AccessLevel.NONE)
    private final AuthorizationStore repository;

    public static GlobalRoleGrant create(AuthorizationStore repository, long userId, long roleId) {
        return new GlobalRoleGrant(repository, userId, roleId);
    }

    /** 领域对象负责选择创建或更新，复用调用方事务。 */
    public void save() { repository.save(this, id == null); }
    public void delete() { repository.delete(this); }

    private GlobalRoleGrant(AuthorizationStore repository, long userId, long roleId) {
        this.repository = java.util.Objects.requireNonNull(repository);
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
