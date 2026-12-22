package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import org.junit.jupiter.api.Test;

class SecondPermanentAdministratorAllowsHandoverIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @Test
    void secondPermanentAdministratorAllowsHandover() throws Exception {
        String username = "outgoing-" + suffix;
        bootstrapFor(username, PASSWORD).run(null);
        long id = identity.credential(username).orElseThrow().userId();
        AdminPrincipal operator = console.operator("Bearer " + console.login(username, PASSWORD, null).accessToken());
        long role = grants.roles().stream().filter(r -> r.code().equals(ConsoleIdentityUseCase.RECOVERY_ROLE)).findFirst().orElseThrow().id();
        String successor = "incoming-" + suffix;
        long other = credentials.provisionUser(new Requests.User(successor, successor, "", List.of()), PASSWORD, "test");
        grants.grant(other, role, new GrantInput(null), "test", operator);
        grants.saveConsoleScope(other, new ConsoleScopeInput(ConsoleScopeKind.PLATFORM, null), "test");
        grants.revoke(id, role, operator);
        assertThat(grants.grants(id)).isEmpty();
    }
}
