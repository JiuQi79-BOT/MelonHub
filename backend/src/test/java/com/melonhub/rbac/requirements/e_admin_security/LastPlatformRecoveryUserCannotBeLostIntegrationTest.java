package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.error.ApiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class LastPlatformRecoveryUserCannotBeLostIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @ParameterizedTest
    @MethodSource("recoveryLossMutations")
    void lastPlatformRecoveryUserCannotBeLost(String mutation) throws Exception {
        String username = "guard-" + suffix;
        bootstrapFor(username, PASSWORD).run(null);
        long id = identity.credential(username).orElseThrow().userId();
        AdminPrincipal operator = console.operator("Bearer " + console.login(username, PASSWORD, null).accessToken());
        long role = grants.roles().stream().filter(r -> r.code().equals(ConsoleIdentityUseCase.RECOVERY_ROLE)).findFirst().orElseThrow().id();
        assertThatThrownBy(() -> {
            switch (mutation) {
                case "scope" -> grants.saveConsoleScope(id, new ConsoleScopeInput(ConsoleScopeKind.APPLICATION, a1), "test");
                case "expiry" -> grants.grant(id, role, new GrantInput(java.time.Instant.now().plusSeconds(3600)), "test");
                case "disable" -> users.userStatus(id, false);
                case "delete" -> users.deleteUser(id);
                case "revoke" -> grants.revoke(id, role, operator);
            }
        }).isInstanceOf(ApiException.class).hasMessageContaining("另一位");
    }
}
