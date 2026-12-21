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
import jakarta.persistence.Version;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "application_apis")
@lombok.AllArgsConstructor
@lombok.Getter
public class ApplicationApi {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private long applicationId;
    private String code;
    private String name;
    private String method;
    private String route;
    private String routeKey;
    private String authorityCode;
    private boolean enabled;
    @Version private long version;

    @ElementCollection
    @CollectionTable(name = "application_api_permissions", joinColumns = @JoinColumn(name = "api_id"))
    @Column(name = "permission_id")
    private Set<Long> permissionIds = new HashSet<>();

    protected ApplicationApi() {}

    public ApplicationApi(long applicationId, String code) {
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
