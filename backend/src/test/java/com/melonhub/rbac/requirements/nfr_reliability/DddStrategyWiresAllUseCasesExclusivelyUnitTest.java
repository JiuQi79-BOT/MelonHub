package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.service.ddd.application.admin.DddAdminRoleService;
import com.melonhub.rbac.service.ddd.application.audit.DddAuditSealService;
import com.melonhub.rbac.service.ddd.application.console.DddAuthService;
import com.melonhub.rbac.service.ddd.application.console.DddConsoleService;
import com.melonhub.rbac.service.ddd.application.governance.DddGovernanceService;
import com.melonhub.rbac.service.ddd.application.identity.DddIdentityService;
import com.melonhub.rbac.service.ddd.application.maintenance.DddMaintenanceService;
import com.melonhub.rbac.service.ddd.application.rbac.DddRbacService;
import com.melonhub.rbac.service.ddd.application.webhook.DddWebhookService;
import com.melonhub.rbac.service.ddd.infrastructure.JpaRbacRepositoryAdapter;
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
class DddStrategyWiresAllUseCasesExclusivelyUnitTest extends BackendStrategyWiringUnitFixture {
    @Test
    @DisplayName("ARCH-06 ddd 策略仅装配全部 10 个 Ddd*Service 与 DDD 适配器，且零 Structured Bean")
    void dddStrategyWiresAllUseCasesExclusively() {
        runner.withPropertyValues("melonhub.backend-strategy=ddd").run(ctx -> {
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase.class).isInstanceOf(com.melonhub.rbac.service.ddd.application.authorization.DddApiCatalogService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.authorization.AuthorizationUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.authorization.AuthorizationUseCase.class).isInstanceOf(com.melonhub.rbac.service.ddd.application.authorization.DddAuthorizationService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class).isInstanceOf(com.melonhub.rbac.service.ddd.application.console.DddConsoleIdentityService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.constraint.ConstraintUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.constraint.ConstraintUseCase.class).isInstanceOf(com.melonhub.rbac.service.ddd.application.constraint.DddConstraintService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.governance.OrganizationImportUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.governance.OrganizationImportUseCase.class).isInstanceOf(com.melonhub.rbac.service.ddd.application.governance.DddOrganizationImportService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase.class).isInstanceOf(com.melonhub.rbac.service.ddd.application.identity.DddIdentityProtocolService.class);
            assertThat(ctx).doesNotHaveBean(com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase.class);
            assertThat(ctx).hasSingleBean(RbacUseCase.class).getBean(RbacUseCase.class).isInstanceOf(DddRbacService.class);
            assertThat(ctx).hasSingleBean(AuthUseCase.class).getBean(AuthUseCase.class).isInstanceOf(DddAuthService.class);
            assertThat(ctx).hasSingleBean(AdminRoleUseCase.class).getBean(AdminRoleUseCase.class).isInstanceOf(DddAdminRoleService.class);
            assertThat(ctx).hasSingleBean(GovernanceUseCase.class).getBean(GovernanceUseCase.class).isInstanceOf(DddGovernanceService.class);
            assertThat(ctx).hasSingleBean(WebhookUseCase.class).getBean(WebhookUseCase.class).isInstanceOf(DddWebhookService.class);
            assertThat(ctx).hasSingleBean(AuditSealUseCase.class).getBean(AuditSealUseCase.class).isInstanceOf(DddAuditSealService.class);
            assertThat(ctx).hasSingleBean(ConsoleUseCase.class).getBean(ConsoleUseCase.class).isInstanceOf(DddConsoleService.class);
            assertThat(ctx).hasSingleBean(MaintenanceUseCase.class).getBean(MaintenanceUseCase.class).isInstanceOf(DddMaintenanceService.class);
            assertThat(ctx).hasSingleBean(IdentityUseCase.class).getBean(IdentityUseCase.class).isInstanceOf(DddIdentityService.class);
            assertThat(ctx).hasSingleBean(JpaRbacRepositoryAdapter.class);
            assertThat(ctx).doesNotHaveBean(StructuredRbacService.class);
        });
    }
}
