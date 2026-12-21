package com.melonhub.rbac.service.fullpower.domain.model;

import com.melonhub.rbac.service.fullpower.domain.repository.AuthorizationStore;

import java.util.HashSet;
import java.util.Set;

@lombok.AllArgsConstructor
@lombok.Getter
public final class ApplicationApi {
    @lombok.Setter private Long id;
    private long applicationId;
    private String code;
    private String name;
    private String method;
    private String route;
    private String routeKey;
    private String authorityCode;
    private boolean enabled;
    private long version;

    private Set<Long> permissionIds = new HashSet<>();

    @lombok.Getter(lombok.AccessLevel.NONE)
    private final AuthorizationStore repository;

    public static ApplicationApi create(AuthorizationStore repository, long applicationId, String code) {
        return new ApplicationApi(repository, applicationId, code);
    }

    /** 领域对象负责选择创建或更新，复用调用方事务。 */
    public void save() { repository.save(this, id == null); }
    public void delete() { repository.delete(this); }

    /** 在绑定前读取同应用权限，不能将其他应用的标识混入映射。 */
    public boolean canBind(Set<Long> ids) {
        java.util.List<ApplicationPermission> available = repository.permissions(ids);
        return available.size() == ids.size() && available.stream().allMatch(p -> p.applicationId() == applicationId);
    }

    private ApplicationApi(AuthorizationStore repository, long applicationId, String code) {
        this.repository = java.util.Objects.requireNonNull(repository);
        this.applicationId = applicationId;
        this.code = code;
    }

    public void configure(String name, String method, String route, String routeKey, boolean enabled) {
        this.name = name;
        this.method = method;
        this.route = route;
        this.routeKey = routeKey;
        this.enabled = enabled;
    }

    public void replacePermissions(Set<Long> ids) {
        permissionIds.retainAll(ids);
        permissionIds.addAll(ids);
    }

    public void setAuthorityCode(String authorityCode) { this.authorityCode = authorityCode; }

    public Long id() { return id; }
    public long applicationId() { return applicationId; }
    public String code() { return code; }
    public String name() { return name; }
    public String method() { return method; }
    public String route() { return route; }
    public String routeKey() { return routeKey; }
    public String authorityCode() { return authorityCode; }
    public boolean enabled() { return enabled; }
    public long version() { return version; }
    public Set<Long> permissionIds() { return Set.copyOf(permissionIds); }
}
