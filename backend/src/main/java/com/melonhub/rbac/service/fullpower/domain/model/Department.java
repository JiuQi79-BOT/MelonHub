package com.melonhub.rbac.service.fullpower.domain.model;

/** 组织树节点。 */
@lombok.Getter
@lombok.Setter
@lombok.experimental.Accessors(chain=true)
public final class Department {
    private Long id;
    private String code;
    private String name;
    private String managerName;
    private Department parent;
    @lombok.Getter(lombok.AccessLevel.NONE)
    private final com.melonhub.rbac.service.fullpower.domain.repository.OrganizationRepository repository;

    private Department(com.melonhub.rbac.service.fullpower.domain.repository.OrganizationRepository repository) {
        this.repository = java.util.Objects.requireNonNull(repository);
    }

    public static Department create(com.melonhub.rbac.service.fullpower.domain.repository.OrganizationRepository repository) {
        return new Department(repository);
    }

    public void save() { repository.save(this, id == null); }
}
