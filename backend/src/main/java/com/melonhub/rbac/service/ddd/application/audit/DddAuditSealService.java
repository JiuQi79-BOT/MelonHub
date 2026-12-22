package com.melonhub.rbac.service.ddd.application.audit;

import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddAuditSealService implements AuditSealUseCase {
    private final DddAuditSealCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddAuditSealService(DddAuditSealCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    @Scheduled(initialDelay = 15_000, fixedDelay = 10_000)
    public void scheduledSeal() {
        catalog.scheduledSeal();
    }

    @Override
    public int sealNow() {
        return catalog.sealNow();
    }

    @Override
    public int purge(int days) {
        return catalog.purge(days);
    }

    @Override
    public Map<String, Object> verify(Long fromSeq, int limit) {
        return catalog.verify(fromSeq, limit);
    }
}
