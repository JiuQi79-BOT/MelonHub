package com.melonhub.rbac.service.fullpower.infrastructure;

import com.melonhub.rbac.service.fullpower.domain.model.Department;
import com.melonhub.rbac.service.fullpower.domain.repository.OrganizationRepository;
import com.melonhub.rbac.dao.OrganizationDao;
import java.util.*;

@org.springframework.stereotype.Repository
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
@lombok.RequiredArgsConstructor
public class JpaOrganizationRepository implements OrganizationRepository {
    private final OrganizationDao dao;

    public void lockConfiguration() { dao.lockConfiguration(); }

    public List<Department> departments() {
        List<com.melonhub.rbac.entity.Department> rows = dao.departments();
        Map<Long, Department> index = new LinkedHashMap<>();
        rows.forEach(d -> index.put(d.getId(), Department.create(this).setId(d.getId()).setCode(d.getCode())
                .setName(d.getName()).setManagerName(d.getManagerName())));
        rows.forEach(d -> index.get(d.getId()).setParent(d.getParent() == null ? null : index.get(d.getParent().getId())));
        return List.copyOf(index.values());
    }

    public void save(Department department, boolean created) {
        com.melonhub.rbac.entity.Department row = created ? new com.melonhub.rbac.entity.Department()
                : dao.department(department.getCode()).orElseThrow();
        row.setCode(department.getCode()).setName(department.getName()).setManagerName(department.getManagerName())
                .setParent(department.getParent() == null ? null : dao.department(department.getParent().getCode()).orElseThrow());
        dao.save(row, created);
        department.setId(row.getId());
    }
}
