package com.melonhub.rbac.service.ddd.application.governance;

import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddGovernanceService implements GovernanceUseCase {
    private final DddGovernanceCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddGovernanceService(DddGovernanceCatalog catalog) {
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
