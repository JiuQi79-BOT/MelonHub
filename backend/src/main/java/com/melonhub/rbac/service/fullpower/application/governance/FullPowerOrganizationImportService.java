package com.melonhub.rbac.service.fullpower.application.governance;

import com.melonhub.rbac.dto.Requests;
import java.util.Map;
import com.melonhub.rbac.service.port.governance.OrganizationImportUseCase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
@Transactional(readOnly = true)
public class FullPowerOrganizationImportService implements OrganizationImportUseCase {
    private final OrganizationImportCatalogService catalog;

    public FullPowerOrganizationImportService(OrganizationImportCatalogService catalog) {
        this.catalog = catalog;
    }

    @Transactional
    @Override
    public Map<String, Object> importHierarchy(Requests.DepartmentImport input, String actor) {
        return catalog.importHierarchy(input, actor);
    }
}
