package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dao.AdminRoleDao;
import com.melonhub.rbac.dao.AuditDao;
import com.melonhub.rbac.dao.AuthDao;
import com.melonhub.rbac.dao.ContextDao;
import com.melonhub.rbac.dao.GovernanceDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dao.WebhookDao;
import com.melonhub.rbac.identity.IdentityTokenService;
import com.melonhub.rbac.service.ddd.application.admin.DddAdminRoleService;
import com.melonhub.rbac.service.ddd.application.audit.DddAuditSealService;
import com.melonhub.rbac.service.ddd.application.console.DddAuthService;
import com.melonhub.rbac.service.ddd.application.console.DddConsoleService;
import com.melonhub.rbac.service.ddd.application.context.DddContextService;
import com.melonhub.rbac.service.ddd.application.governance.DddGovernanceService;
import com.melonhub.rbac.service.ddd.application.identity.DddIdentityService;
import com.melonhub.rbac.service.ddd.application.maintenance.DddMaintenanceService;
import com.melonhub.rbac.service.ddd.application.rbac.DddRbacService;
import com.melonhub.rbac.service.ddd.application.webhook.DddWebhookService;
import com.melonhub.rbac.service.ddd.infrastructure.JpaRbacRepositoryAdapter;
import com.melonhub.rbac.service.fullpower.application.admin.FullPowerAdminRoleService;
import com.melonhub.rbac.service.fullpower.application.audit.FullPowerAuditSealService;
import com.melonhub.rbac.service.fullpower.application.console.FullPowerAuthService;
import com.melonhub.rbac.service.fullpower.application.console.FullPowerConsoleService;
import com.melonhub.rbac.service.fullpower.application.context.FullPowerContextService;
import com.melonhub.rbac.service.fullpower.application.governance.FullPowerGovernanceService;
import com.melonhub.rbac.service.fullpower.application.identity.FullPowerIdentityService;
import com.melonhub.rbac.service.fullpower.application.maintenance.FullPowerMaintenanceService;
import com.melonhub.rbac.service.fullpower.application.rbac.FullPowerRbacService;
import com.melonhub.rbac.service.fullpower.application.webhook.FullPowerWebhookService;
import com.melonhub.rbac.service.port.admin.AdminRoleUseCase;
import com.melonhub.rbac.service.port.audit.AuditSealUseCase;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import com.melonhub.rbac.service.port.console.ConsoleUseCase;
import com.melonhub.rbac.service.port.context.ContextUseCase;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.maintenance.MaintenanceUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import com.melonhub.rbac.service.structured.admin.StructuredAdminRoleService;
import com.melonhub.rbac.service.structured.audit.StructuredAuditSealService;
import com.melonhub.rbac.service.structured.console.StructuredAuthService;
import com.melonhub.rbac.service.structured.console.StructuredConsoleService;
import com.melonhub.rbac.service.structured.context.StructuredContextService;
import com.melonhub.rbac.service.structured.governance.StructuredGovernanceService;
import com.melonhub.rbac.service.structured.identity.StructuredIdentityService;
import com.melonhub.rbac.service.structured.maintenance.StructuredMaintenanceService;
import com.melonhub.rbac.service.structured.rbac.StructuredRbacService;
import com.melonhub.rbac.service.structured.webhook.StructuredWebhookService;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Spring 条件装配双策略切换测试：在纯内存环境下验证 melonhub.backend-strategy=structured 与 ddd
 * 均能零冲突装配全部 10 个用例端口，且另一套实现完全不加载。
 */
class BackendStrategyWiringUnitTest {

    @Configuration
    @ComponentScan(basePackages = {
            "com.melonhub.rbac.service.structured",
            "com.melonhub.rbac.service.ddd.application",
            "com.melonhub.rbac.service.ddd.infrastructure",
            "com.melonhub.rbac.service.fullpower.application",
            "com.melonhub.rbac.service.fullpower.domain.collaboration",
            "com.melonhub.rbac.service.fullpower.infrastructure"
    })
    static class StubInfrastructureConfig {
        @Bean com.melonhub.rbac.dao.AuthorizationDao authorizationDao() { return mock(com.melonhub.rbac.dao.AuthorizationDao.class); }
        @Bean com.melonhub.rbac.dao.OrganizationDao organizationDao() { return mock(com.melonhub.rbac.dao.OrganizationDao.class); }
        @Bean jakarta.persistence.EntityManager em() { return mock(jakarta.persistence.EntityManager.class); }
        @Bean com.melonhub.rbac.security.integrity.RecordProtection protection() {
            return mock(com.melonhub.rbac.security.integrity.RecordProtection.class);
        }
        @Bean com.melonhub.rbac.security.integrity.SignedRows signedRows() {
            return mock(com.melonhub.rbac.security.integrity.SignedRows.class);
        }
        @Bean com.melonhub.rbac.dao.RolePermissionIntegrity linkIntegrity() {
            return mock(com.melonhub.rbac.dao.RolePermissionIntegrity.class);
        }
        @Bean RbacDao rbacDao() { return mock(RbacDao.class); }
        @Bean ContextDao contextDao() { return mock(ContextDao.class); }
        @Bean AuthDao authDao() { return mock(AuthDao.class); }
        @Bean AdminRoleDao adminRoleDao() { return mock(AdminRoleDao.class); }
        @Bean GovernanceDao governanceDao() { return mock(GovernanceDao.class); }
        @Bean WebhookDao webhookDao() { return mock(WebhookDao.class); }
        @Bean AuditDao auditDao() { return mock(AuditDao.class); }
        @Bean IdentityDao identityDao() { return mock(IdentityDao.class); }
        @Bean PermissionCache permissionCache() { return mock(PermissionCache.class); }
        @Bean PlatformTransactionManager transactionManager() { return mock(PlatformTransactionManager.class); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
        @Bean Validator validator() { return mock(Validator.class); }
        @Bean PasswordEncoder identityPasswordEncoder() { return new BCryptPasswordEncoder(4); }
        @Bean IdentityTokenService identityTokenService() {
            return new IdentityTokenService("unit-test-secret-unit-test-secret-32", "https://identity.test", 7200);
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StubInfrastructureConfig.class)
            .withPropertyValues(
                    "melonhub.admin-username=admin",
                    "melonhub.admin-password=ValidBootstrapPass!123",
                    "melonhub.backend-strategy=structured",
                    "melonhub.fullpower.r2dbc-url=r2dbc:mysql://127.0.0.1:3306/melonhub_rbac_test",
                    "melonhub.fullpower.r2dbc-username=test-only",
                    "melonhub.webhooks.delivery=false"
            );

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
            assertThat(ctx).hasSingleBean(ContextUseCase.class).getBean(ContextUseCase.class).isInstanceOf(StructuredContextService.class);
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
            assertThat(ctx).hasSingleBean(ContextUseCase.class).getBean(ContextUseCase.class).isInstanceOf(DddContextService.class);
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
            assertThat(ctx).hasSingleBean(ContextUseCase.class).getBean(ContextUseCase.class).isInstanceOf(FullPowerContextService.class);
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
