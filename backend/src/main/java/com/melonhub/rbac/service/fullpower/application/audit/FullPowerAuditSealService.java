package com.melonhub.rbac.service.fullpower.application.audit;

import com.melonhub.rbac.service.fullpower.domain.model.AuditHashChainAggregate;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * DDD 应用服务：审计日志哈希链封存、前缀裁剪与完整性校验。
 * 所有链哈希计算、前缀上界和断链/篡改/尾缺判定均由 {@link AuditHashChainAggregate} 领域聚合根执行。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerAuditSealService implements AuditSealUseCase {
    private final AuditSealCatalogService catalog;

    public FullPowerAuditSealService(AuditSealCatalogService catalog) {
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
