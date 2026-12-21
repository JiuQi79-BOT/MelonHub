package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;

import com.melonhub.rbac.service.port.authorization.GovernanceKind;
import com.melonhub.rbac.service.port.authorization.GovernanceStatus;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** 保存全局角色申请或单笔授权复核的影响范围与处理结果。历史标识在源记录删除后继续保留。 */

@lombok.AllArgsConstructor
@lombok.Getter
public final class GlobalRoleGovernance {

    @lombok.Setter private Long id;

    private GovernanceKind kind;

    private GovernanceStatus status;
    private long userId;
    private long roleId;
    private String roleCode;
    private Long sourceApplicationId;
    private String reason;
    private Integer durationDays;
    private String grantId;
    private Instant expiresAt;
    private String openedBy;
    private Instant openedAt;
    private String decidedBy;
    private Instant decidedAt;
    private String decisionComment;
    private Boolean openSlot;

    private Set<Long> applicationIds = new HashSet<>();

    @lombok.Getter(lombok.AccessLevel.NONE)
    private final AuthorizationStore repository;

    public static GlobalRoleGovernance create(AuthorizationStore repository, GovernanceKind kind, long userId, GlobalRole role, Set<Long> applications,
                                Long sourceApplicationId, String reason, Integer durationDays,
                                GlobalRoleGrant grant, String openedBy) {
        return new GlobalRoleGovernance(repository, kind, userId, role, applications, sourceApplicationId, reason, durationDays, grant, openedBy);
    }

    /** 领域对象负责选择创建或更新，复用调用方事务。 */
    public void save() { repository.save(this, id == null); }

    private GlobalRoleGovernance(AuthorizationStore repository, GovernanceKind kind, long userId, GlobalRole role, Set<Long> applications,
                                Long sourceApplicationId, String reason, Integer durationDays,
                                GlobalRoleGrant grant, String openedBy) {
        this.repository = java.util.Objects.requireNonNull(repository);
        this.kind = kind;
        this.status = kind == GovernanceKind.REQUEST ? GovernanceStatus.PENDING : GovernanceStatus.OPEN;
        this.userId = userId;
        this.roleId = role.id();
        this.roleCode = role.code();
        this.applicationIds.addAll(applications);
        this.sourceApplicationId = sourceApplicationId;
        this.reason = reason;
        this.durationDays = durationDays;
        this.grantId = grant == null ? null : grant.grantId();
        this.expiresAt = grant == null ? null : grant.expiresAt();
        this.openedBy = openedBy;
        this.openedAt = Instant.now();
        this.openSlot = true;
    }

    public void close(GovernanceStatus outcome, String actor, String comment) {
        status = outcome;
        decidedBy = actor;
        decidedAt = Instant.now();
        decisionComment = comment;
        openSlot = null;
    }

    public void recordApproval(String approvedGrantId, Instant expiry) {
        grantId = approvedGrantId;
        expiresAt = expiry;
    }

    public Long id() { return id; }
    public GovernanceKind kind() { return kind; }
    public GovernanceStatus status() { return status; }
    public long userId() { return userId; }
    public long roleId() { return roleId; }
    public String roleCode() { return roleCode; }
    public Long sourceApplicationId() { return sourceApplicationId; }
    public String reason() { return reason; }
    public Integer durationDays() { return durationDays; }
    public String grantId() { return grantId; }
    public Instant expiresAt() { return expiresAt; }
    public String openedBy() { return openedBy; }
    public Instant openedAt() { return openedAt; }
    public String decidedBy() { return decidedBy; }
    public Instant decidedAt() { return decidedAt; }
    public String decisionComment() { return decisionComment; }
    public Set<Long> applicationIds() { return Set.copyOf(applicationIds); }
}
