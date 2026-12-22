package com.melonhub.rbac.service.ddd.application.maintenance;

import com.melonhub.rbac.service.port.maintenance.MaintenanceUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnExpression("'${melonhub.maintenance.enabled:true}'.equalsIgnoreCase('true') and '${melonhub.backend-strategy:structured}'.equalsIgnoreCase('ddd')")
public class DddMaintenanceService implements MaintenanceUseCase {
    private final DddMaintenanceCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddMaintenanceService(DddMaintenanceCatalog catalog) {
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
