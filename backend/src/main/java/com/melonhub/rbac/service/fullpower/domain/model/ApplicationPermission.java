package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;

@lombok.AllArgsConstructor
@lombok.Getter
public final class ApplicationPermission {
    public enum Kind { LOGIN, MENU, PAGE, BUTTON }

    @lombok.Setter private Long id;
    private long applicationId;
    private Long parentId;
    private String code;
    private String name;
    private Kind kind;
    private String route;
    private int sortOrder;
    private boolean enabled;

    @lombok.Getter(lombok.AccessLevel.NONE)
    private final AuthorizationStore repository;

    public static ApplicationPermission create(AuthorizationStore repository, long applicationId) {
        return new ApplicationPermission(repository, applicationId);
    }

    /** 领域对象负责选择创建或更新，复用调用方事务。 */
    public void save() { repository.save(this, id == null); }
    public void delete() { repository.delete(this); }

    private ApplicationPermission(AuthorizationStore repository, long applicationId) {
        this.repository = java.util.Objects.requireNonNull(repository);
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
