package com.melonhub.rbac.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "global_roles")
@lombok.AllArgsConstructor
@lombok.Getter
public class GlobalRole {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String code;
    private String name;
    private String description;
    private boolean enabled;

    @ElementCollection
    @CollectionTable(name = "global_role_inheritances", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "parent_id")
    private Set<Long> parentIds = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "global_role_permissions", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "permission_id")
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
