package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;
import java.util.HashSet;
import java.util.Set;

@lombok.AllArgsConstructor
@lombok.Getter
public final class GlobalRole {
    @lombok.Setter private Long id;
    private String code;
    private String name;
    private String description;
    private boolean enabled;

    private Set<Long> parentIds = new HashSet<>();

    private Set<Long> permissionIds = new HashSet<>();

    private final AuthorizationStore repository;

    public static GlobalRole create(AuthorizationStore repository) {
        return new GlobalRole(null, null, null, "", false, new HashSet<>(), new HashSet<>(), repository);
    }

    public void save() { repository.save(this, id == null); }

    public void delete() { repository.delete(this); }

    public void configure(String code, String name, String description, boolean enabled, Set<Long> parents, Set<Long> permissions) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.enabled = enabled;
        parentIds.retainAll(parents);
        parentIds.addAll(parents);
        permissionIds.retainAll(permissions);
        permissionIds.addAll(permissions);
    }

    public Long id() { return id; }
    public String code() { return code; }
    public String name() { return name; }
    public String description() { return description; }
    public boolean enabled() { return enabled; }
    public Set<Long> parentIds() { return Set.copyOf(parentIds); }
    public Set<Long> permissionIds() { return Set.copyOf(permissionIds); }

    /** 只在当前事务按角色定位用户授予，避免调用者交换主键参数。 */
    public java.util.Optional<GlobalRoleGrant> grantFor(long userId) {
        return repository.grant(userId, id);
    }

    public GlobalRoleGrant existingOrNewGrant(long userId) {
        return grantFor(userId).orElseGet(() -> GlobalRoleGrant.create(repository, userId, id));
    }
}
