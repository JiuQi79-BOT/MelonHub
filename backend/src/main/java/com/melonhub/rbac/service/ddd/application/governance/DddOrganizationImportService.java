package com.melonhub.rbac.service.ddd.application.governance;

import com.melonhub.rbac.dto.Requests.DepartmentImportRow;

import com.melonhub.rbac.service.port.governance.OrganizationImportUseCase;
import com.melonhub.rbac.service.ddd.domain.repository.OrganizationRepository;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.ddd.domain.model.Department;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddOrganizationImportService implements OrganizationImportUseCase {
    private final OrganizationRepository dao;
    private final RbacUseCase rbac;

    public DddOrganizationImportService(OrganizationRepository dao, RbacUseCase rbac) {
        this.dao = dao;
        this.rbac = rbac;
    }

    @Transactional
    public Map<String, Object> importHierarchy(Requests.DepartmentImport input, String actor) {
        dao.lockConfiguration();
        List<DepartmentImportRow> rows = input.departments();
        HashMap<String, DepartmentImportRow> incoming = new HashMap<String, Requests.DepartmentImportRow>();
        HashSet<String> names = new HashSet<String>();
        for (DepartmentImportRow row : rows) {
            if (incoming.putIfAbsent(row.code(), row) != null || !names.add(row.name())) {
                throw ApiException.conflict("导入部门的编码或名称重复");
            }
        }

        HashMap<String, Department> existing = new HashMap<String, Department>();
        for (Department department : dao.departments()) existing.put(department.getCode(), department);
        HashMap<String, String> parentCodes = new HashMap<String, String>();
        for (Department department : existing.values()) {
            parentCodes.put(department.getCode(), department.getParent() == null ? null : department.getParent().getCode());
        }
        for (DepartmentImportRow row : rows) parentCodes.put(row.code(), row.parentCode());
        for (DepartmentImportRow row : rows) {
            HashSet<String> path = new HashSet<String>();
            for (String code = row.code(); code != null; code = parentCodes.get(code)) {
                if (!parentCodes.containsKey(code)) throw ApiException.bad("部门父节点不存在: " + code);
                if (!path.add(code)) throw ApiException.conflict("部门关系不能形成循环: " + row.code());
            }
        }
        int created = 0;
        int updated = 0;
        for (DepartmentImportRow row : rows) {
            if (row.parentCode() != null && !existing.containsKey(row.parentCode())) {
                throw ApiException.bad("部门父节点不存在或必须先于子节点导入: " + row.code());
            }
            Department department = existing.get(row.code());
            boolean create = department == null;
            if (create) department = new Department().setCode(row.code());
            Department parent = existing.get(row.parentCode());
            if (!create && (!department.getName().equals(row.name()) || !java.util.Objects.equals(department.getParent(), parent)
                    || (department.getManagerName() != null && !department.getManagerName().equals(row.managerName())))) {
                throw ApiException.conflict("部门编码已用于不同的现有记录: " + row.code());
            }
            department.setName(row.name()).setManagerName(row.managerName()).setParent(parent);
            dao.save(department, create);
            existing.put(row.code(), department);
            if (create) created++;
            else updated++;
        }
        rbac.audit(actor, "ORGANIZATION_IMPORTED", "departments", null, null,
                "新建 " + created + "，更新 " + updated + "，部门数 " + rows.size());
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("created", created);
        result.put("updated", updated);
        result.put("total", rows.size());
        return result;
    }
}
