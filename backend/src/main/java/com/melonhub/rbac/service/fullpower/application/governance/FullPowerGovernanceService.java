package com.melonhub.rbac.service.fullpower.application.governance;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：授权治理（角色申请审批、定期权限复核、分配到期清理、批量导入、清单同步与反查报表）。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerGovernanceService implements GovernanceUseCase {
    private final GovernanceCatalogService catalog;

    public FullPowerGovernanceService(GovernanceCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public int expireAssignments(int limit) {
        return catalog.expireAssignments(limit);
    }

    @Override
    @Transactional
    public Map<String, Object> importUsers(Requests.UserImport body, String actor) {
        return catalog.importUsers(body, actor);
    }

}
