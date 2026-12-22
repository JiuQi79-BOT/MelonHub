package com.melonhub.rbac.dto;

import com.melonhub.rbac.service.port.authorization.GovernanceStatus;

import com.melonhub.rbac.service.port.authorization.GovernanceKind;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class AuthorizationContracts {
    private static final String CODE = "[a-zA-Z0-9][a-zA-Z0-9_.:-]{0,99}";

    private AuthorizationContracts() {}

    public enum PermissionKind { LOGIN, MENU, PAGE, BUTTON }

    public record PermissionInput(@Positive Long parentId, @NotBlank @Pattern(regexp = CODE) String code,
                                  @NotBlank @Size(max = 100) String name, @NotNull PermissionKind kind,
                                  @Size(max = 500) String route, @PositiveOrZero int sortOrder, @NotNull Boolean enabled) {}
    public record Permission(long id, long applicationId, Long parentId, String code, String name,
                             PermissionKind kind, String route, int sortOrder, boolean enabled) {}

    public record RoleInput(@NotBlank @Pattern(regexp = CODE) String code, @NotBlank @Size(max = 100) String name,
                            @Size(max = 500) String description, @NotNull Boolean enabled,
                            @NotNull @Size(max = 1000) Set<@NotNull @Positive Long> parentIds,
                            @NotNull @Size(max = 1000) Set<@NotNull @Positive Long> permissionIds) {}
    public record Role(long id, String code, String name, String description, boolean enabled,
                       Set<Long> parentIds, Set<Long> permissionIds) {}

    public record GrantInput(Instant expiresAt) {}
    public record GrantImportRow(@NotBlank @Size(max = 100) String externalId,
                                 @NotBlank @Pattern(regexp = CODE) String roleCode, Instant expiresAt) {}
    public record GrantImportInput(@NotNull @Size(min = 1, max = 500) List<@NotNull @Valid GrantImportRow> grants) {}
    public record Grant(long roleId, String grantId, String grantedBy, Instant expiresAt) {}
    public enum ConsoleScopeKind { PLATFORM, DEPARTMENT, APPLICATION }
    public record ConsoleScopeInput(@NotNull ConsoleScopeKind kind, @Positive Long targetId,
                                    @JsonInclude(JsonInclude.Include.NON_NULL)
                                    @Size(min = 1, max = 200) Set<@NotNull @Positive Long> departmentIds) {
        public ConsoleScopeInput(ConsoleScopeKind kind, Long targetId) { this(kind, targetId, null); }
    }
    public record AuditScopeInput(@NotNull @Size(max = 200) Set<@NotNull @Positive Long> departmentIds) {}
    public enum GovernanceDecision { APPROVE, REJECT, KEEP, REVOKE }
    public record GlobalRequestInput(@NotBlank @Size(max = 100) String externalId, @Positive long roleId,
                                     @NotBlank @Size(max = 500) String reason, @Min(1) @Max(3650) Integer durationDays) {}
    public record GlobalReviewInput(@Positive long userId, @Positive long roleId, @NotBlank @Size(max = 500) String reason) {}
    public record GlobalDecisionInput(@NotNull GovernanceDecision decision, @Size(max = 500) String comment,
                                      @NotNull Set<@NotNull @Positive Long> applicationIds) {}
    public record GlobalGovernanceView(long id, GovernanceKind kind, GovernanceStatus status, long userId,
                                       long roleId, String roleCode, Set<Long> applicationIds, String reason,
                                       Integer durationDays, String grantId, Instant expiresAt, String openedBy,
                                       Instant openedAt, String decidedBy, Instant decidedAt, String decisionComment) {}
    public record EffectivePermissions(long userId, long applicationId, boolean loginAllowed,
                                       List<Permission> direct, List<Permission> inherited) {
        public boolean allows(String code) {
            return loginAllowed && (direct.stream().anyMatch(permission -> permission.code().equals(code))
                    || inherited.stream().anyMatch(permission -> permission.code().equals(code)));
        }
    }
}
