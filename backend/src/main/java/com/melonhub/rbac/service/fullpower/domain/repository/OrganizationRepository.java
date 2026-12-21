package com.melonhub.rbac.service.fullpower.domain.repository;

import com.melonhub.rbac.service.fullpower.domain.model.Department;
public interface OrganizationRepository {
    void lockConfiguration();
    java.util.List<Department> departments();
    void save(Department department, boolean created);
}
