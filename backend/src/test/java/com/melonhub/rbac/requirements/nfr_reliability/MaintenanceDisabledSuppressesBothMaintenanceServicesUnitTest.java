package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.service.port.maintenance.MaintenanceUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;

/** 独立用例。 */
class MaintenanceDisabledSuppressesBothMaintenanceServicesUnitTest extends BackendStrategyWiringUnitFixture {
    @Test
    @DisplayName("ARCH-07 关闭 maintenance.enabled 时，structured 与 ddd 策略均不注册定时维护 Bean")
    void maintenanceDisabledSuppressesBothMaintenanceServices() {
        runner.withPropertyValues("melonhub.backend-strategy=structured", "melonhub.maintenance.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(MaintenanceUseCase.class));
        runner.withPropertyValues("melonhub.backend-strategy=ddd", "melonhub.maintenance.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(MaintenanceUseCase.class));
        runner.withPropertyValues("melonhub.backend-strategy=fullpower", "melonhub.maintenance.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(MaintenanceUseCase.class));
    }
}
