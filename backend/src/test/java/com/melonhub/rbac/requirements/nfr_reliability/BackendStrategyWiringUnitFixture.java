package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dao.AdminRoleDao;
import com.melonhub.rbac.dao.AuditDao;
import com.melonhub.rbac.dao.AuthDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dao.WebhookDao;
import com.melonhub.rbac.identity.IdentityTokenService;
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
import com.melonhub.rbac.service.structured.admin.StructuredAdminRoleService;
import com.melonhub.rbac.service.structured.audit.StructuredAuditSealService;
import com.melonhub.rbac.service.structured.console.StructuredAuthService;
import com.melonhub.rbac.service.structured.console.StructuredConsoleService;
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
abstract class BackendStrategyWiringUnitFixture {

    @org.springframework.boot.test.context.TestConfiguration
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
        @Bean AuthDao authDao() { return mock(AuthDao.class); }
        @Bean AdminRoleDao adminRoleDao() { return mock(AdminRoleDao.class); }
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

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StubInfrastructureConfig.class)
            .withPropertyValues(
                    "melonhub.admin-username=admin",
                    "melonhub.admin-password=ValidBootstrapPass!123",
                    "melonhub.backend-strategy=structured",
                    "melonhub.fullpower.r2dbc-url=r2dbc:mysql://127.0.0.1:3306/melonhub_rbac_test",
                    "melonhub.fullpower.r2dbc-username=test-only",
                    "melonhub.webhooks.delivery=false"
            );

}
