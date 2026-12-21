package com.melonhub.rbac.service.ddd.domain.model;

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

    public GlobalRole() {}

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
}
