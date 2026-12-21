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
}
