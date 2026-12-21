package com.melonhub.rbac.service.fullpower.application.maintenance;

import com.melonhub.rbac.service.port.maintenance.MaintenanceUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * DDD 应用服务：周期性后台维护调度（角色分配到期清理、过期会话/上下文/投递清理与审计保留期裁剪）。
 */
@Service
@ConditionalOnExpression("'${melonhub.maintenance.enabled:true}'.equalsIgnoreCase('true') and '${melonhub.backend-strategy:structured}'.equalsIgnoreCase('fullpower')")
public class FullPowerMaintenanceService implements MaintenanceUseCase {
    private final MaintenanceCatalogService catalog;

    public FullPowerMaintenanceService(MaintenanceCatalogService catalog) {
        this.catalog = catalog;
    }

    @Override
    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void expireAssignments() {
        catalog.expireAssignments();
    }

    @Override
    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void purgeExpired() {
        catalog.purgeExpired();
    }

    @Override
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Shanghai")
    public void purgeAudit() {
        catalog.purgeAudit();
    }

}
