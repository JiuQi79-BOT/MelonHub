package com.melonhub.rbac.entity;

import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GovernanceStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** 保存全局角色申请或单笔授权复核的影响范围与处理结果。历史标识在源记录删除后继续保留。 */
@Entity
@Table(name = "global_role_governance")
@lombok.AllArgsConstructor
@lombok.Getter
public class GlobalRoleGovernance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private GovernanceKind kind;
    @Enumerated(EnumType.STRING)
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

    @ElementCollection
    @CollectionTable(name = "global_role_governance_applications", joinColumns = @JoinColumn(name = "case_id"))
    @Column(name = "application_id")
    private Set<Long> applicationIds = new HashSet<>();

    protected GlobalRoleGovernance() {}

    public GlobalRoleGovernance(GovernanceKind kind, long userId, GlobalRole role, Set<Long> applications,
                                Long sourceApplicationId, String reason, Integer durationDays,
                                GlobalRoleGrant grant, String openedBy) {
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
