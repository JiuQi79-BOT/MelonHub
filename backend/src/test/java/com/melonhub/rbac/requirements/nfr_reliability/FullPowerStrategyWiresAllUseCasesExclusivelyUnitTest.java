package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.service.ddd.application.rbac.DddRbacService;
import com.melonhub.rbac.service.fullpower.application.admin.FullPowerAdminRoleService;
import com.melonhub.rbac.service.fullpower.application.audit.FullPowerAuditSealService;
import com.melonhub.rbac.service.fullpower.application.console.FullPowerAuthService;
import com.melonhub.rbac.service.fullpower.application.console.FullPowerConsoleService;
import com.melonhub.rbac.service.fullpower.application.governance.FullPowerGovernanceService;
import com.melonhub.rbac.service.fullpower.application.identity.FullPowerIdentityService;
import com.melonhub.rbac.service.fullpower.application.maintenance.FullPowerMaintenanceService;
import com.melonhub.rbac.service.fullpower.application.rbac.FullPowerRbacService;
import com.melonhub.rbac.service.fullpower.application.webhook.FullPowerWebhookService;
import com.melonhub.rbac.service.port.admin.AdminRoleUseCase;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.console.ConsoleUseCase;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.maintenance.MaintenanceUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import com.melonhub.rbac.service.structured.rbac.StructuredRbacService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;

/** 独立用例。 */
class FullPowerStrategyWiresAllUseCasesExclusivelyUnitTest extends BackendStrategyWiringUnitFixture {
    @Test
    @DisplayName("ARCH-08 fullpower 策略仅装配全部 FullPower*Service，且零 Structured/DDD Bean")
    void fullPowerStrategyWiresAllUseCasesExclusively() {
        runner.withPropertyValues("melonhub.backend-strategy=fullpower").run(ctx -> {
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.authorization.FullPowerApiCatalogService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.authorization.AuthorizationUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.authorization.AuthorizationUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.authorization.FullPowerAuthorizationService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.console.FullPowerConsoleIdentityService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.constraint.ConstraintUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.constraint.ConstraintUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.constraint.FullPowerConstraintService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.governance.OrganizationImportUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.governance.OrganizationImportUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.governance.FullPowerOrganizationImportService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.identity.FullPowerIdentityProtocolService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase.class).isInstanceOf(com.melonhub.rbac.service.fullpower.application.identity.FullPowerReactiveIdentityService.class);
            assertThat(ctx).hasSingleBean(RbacUseCase.class).getBean(RbacUseCase.class).isInstanceOf(FullPowerRbacService.class);
            assertThat(ctx).hasSingleBean(AuthUseCase.class).getBean(AuthUseCase.class).isInstanceOf(FullPowerAuthService.class);
            assertThat(ctx).hasSingleBean(AdminRoleUseCase.class).getBean(AdminRoleUseCase.class).isInstanceOf(FullPowerAdminRoleService.class);
            assertThat(ctx).hasSingleBean(GovernanceUseCase.class).getBean(GovernanceUseCase.class).isInstanceOf(FullPowerGovernanceService.class);
            assertThat(ctx).hasSingleBean(WebhookUseCase.class).getBean(WebhookUseCase.class).isInstanceOf(FullPowerWebhookService.class);
            assertThat(ctx).hasSingleBean(AuditSealUseCase.class).getBean(AuditSealUseCase.class).isInstanceOf(FullPowerAuditSealService.class);
            assertThat(ctx).hasSingleBean(ConsoleUseCase.class).getBean(ConsoleUseCase.class).isInstanceOf(FullPowerConsoleService.class);
            assertThat(ctx).hasSingleBean(MaintenanceUseCase.class).getBean(MaintenanceUseCase.class).isInstanceOf(FullPowerMaintenanceService.class);
            assertThat(ctx).hasSingleBean(IdentityUseCase.class).getBean(IdentityUseCase.class).isInstanceOf(FullPowerIdentityService.class);
            assertThat(ctx).doesNotHaveBean(StructuredRbacService.class);
            assertThat(ctx).doesNotHaveBean(DddRbacService.class);
        });
    }
}
