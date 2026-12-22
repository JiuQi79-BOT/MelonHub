package com.melonhub.rbac.service.ddd.application.governance;

import com.melonhub.rbac.service.port.governance.OrganizationImportUseCase;
import com.melonhub.rbac.dto.Requests;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
@Transactional(readOnly = true)
public class DddOrganizationImportService implements OrganizationImportUseCase {
    private final DddOrganizationImportCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddOrganizationImportService(DddOrganizationImportCatalog catalog) {
        this.catalog = catalog;
    }

    @Transactional
    public Map<String, Object> importHierarchy(Requests.DepartmentImport input, String actor) {
        return catalog.importHierarchy(input, actor);
    }
}
