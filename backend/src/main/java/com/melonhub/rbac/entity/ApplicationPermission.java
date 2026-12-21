package com.melonhub.rbac.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_permissions")
@lombok.AllArgsConstructor
@lombok.Getter
public class ApplicationPermission {
    public enum Kind { LOGIN, MENU, PAGE, BUTTON }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private long applicationId;
    private Long parentId;
    private String code;
    private String name;
    @Enumerated(EnumType.STRING) private Kind kind;
    private String route;
    private int sortOrder;
    private boolean enabled;

    protected ApplicationPermission() {}

    public ApplicationPermission(long applicationId) {
        this.applicationId = applicationId;
    }

    public void configure(Long parentId, String code, String name, Kind kind, String route, int sortOrder, boolean enabled) {
        this.parentId = parentId;
        this.code = code;
        this.name = name;
        this.kind = kind;
        this.route = route;
        this.sortOrder = sortOrder;
        this.enabled = enabled;
    }

    public Long id() { return id; }
    public long applicationId() { return applicationId; }
    public Long parentId() { return parentId; }
    public String code() { return code; }
    public String name() { return name; }
    public Kind kind() { return kind; }
    public String route() { return route; }
    public int sortOrder() { return sortOrder; }
    public boolean enabled() { return enabled; }
}
