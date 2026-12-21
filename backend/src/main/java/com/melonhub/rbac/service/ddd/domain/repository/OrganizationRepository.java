package com.melonhub.rbac.service.ddd.domain.repository;

import com.melonhub.rbac.service.ddd.domain.model.Department;
public interface OrganizationRepository {
    void lockConfiguration();
    java.util.List<Department> departments();
    void save(Department department, boolean created);
}
