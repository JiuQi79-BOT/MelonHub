package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.service.ddd.application.rbac.DddRbacService;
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
import com.melonhub.rbac.service.structured.admin.StructuredAdminRoleService;
import com.melonhub.rbac.service.structured.audit.StructuredAuditSealService;
import com.melonhub.rbac.service.structured.console.StructuredAuthService;
import com.melonhub.rbac.service.structured.console.StructuredConsoleService;
import com.melonhub.rbac.service.structured.governance.StructuredGovernanceService;
import com.melonhub.rbac.service.structured.identity.StructuredIdentityService;
import com.melonhub.rbac.service.structured.maintenance.StructuredMaintenanceService;
import com.melonhub.rbac.service.structured.rbac.StructuredRbacService;
import com.melonhub.rbac.service.structured.webhook.StructuredWebhookService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;

/** 独立用例。 */
class StructuredStrategyWiresAllUseCasesExclusivelyUnitTest extends BackendStrategyWiringUnitFixture {
    @Test
    @DisplayName("ARCH-05 默认或 structured 策略仅装配全部 10 个 Structured*Service，且零 DDD Bean")
    void structuredStrategyWiresAllUseCasesExclusively() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.authorization.ApiCatalogUseCase.class).isInstanceOf(com.melonhub.rbac.service.structured.authorization.StructuredApiCatalogService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.authorization.AuthorizationUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.authorization.AuthorizationUseCase.class).isInstanceOf(com.melonhub.rbac.service.structured.authorization.StructuredAuthorizationService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase.class).isInstanceOf(com.melonhub.rbac.service.structured.console.StructuredConsoleIdentityService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.constraint.ConstraintUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.constraint.ConstraintUseCase.class).isInstanceOf(com.melonhub.rbac.service.structured.constraint.StructuredConstraintService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.governance.OrganizationImportUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.governance.OrganizationImportUseCase.class).isInstanceOf(com.melonhub.rbac.service.structured.governance.StructuredOrganizationImportService.class);
            assertThat(ctx).hasSingleBean(com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase.class)
                    .getBean(com.melonhub.rbac.service.port.identity.IdentityProtocolUseCase.class).isInstanceOf(com.melonhub.rbac.service.structured.identity.StructuredIdentityProtocolService.class);
            assertThat(ctx).doesNotHaveBean(com.melonhub.rbac.service.port.identity.ReactiveIdentityUseCase.class);
            assertThat(ctx).hasSingleBean(RbacUseCase.class).getBean(RbacUseCase.class).isInstanceOf(StructuredRbacService.class);
            assertThat(ctx).hasSingleBean(AuthUseCase.class).getBean(AuthUseCase.class).isInstanceOf(StructuredAuthService.class);
            assertThat(ctx).hasSingleBean(AdminRoleUseCase.class).getBean(AdminRoleUseCase.class).isInstanceOf(StructuredAdminRoleService.class);
            assertThat(ctx).hasSingleBean(GovernanceUseCase.class).getBean(GovernanceUseCase.class).isInstanceOf(StructuredGovernanceService.class);
            assertThat(ctx).hasSingleBean(WebhookUseCase.class).getBean(WebhookUseCase.class).isInstanceOf(StructuredWebhookService.class);
            assertThat(ctx).hasSingleBean(AuditSealUseCase.class).getBean(AuditSealUseCase.class).isInstanceOf(StructuredAuditSealService.class);
            assertThat(ctx).hasSingleBean(ConsoleUseCase.class).getBean(ConsoleUseCase.class).isInstanceOf(StructuredConsoleService.class);
            assertThat(ctx).hasSingleBean(MaintenanceUseCase.class).getBean(MaintenanceUseCase.class).isInstanceOf(StructuredMaintenanceService.class);
            assertThat(ctx).hasSingleBean(IdentityUseCase.class).getBean(IdentityUseCase.class).isInstanceOf(StructuredIdentityService.class);
            assertThat(ctx).doesNotHaveBean(DddRbacService.class);
            assertThat(ctx).doesNotHaveBean(JpaRbacRepositoryAdapter.class);
        });
    }
}
