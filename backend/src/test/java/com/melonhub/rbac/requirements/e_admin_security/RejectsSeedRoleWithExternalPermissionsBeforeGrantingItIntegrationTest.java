package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class RejectsSeedRoleWithExternalPermissionsBeforeGrantingItIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @Test
    void rejectsSeedRoleWithExternalPermissionsBeforeGrantingIt() {
        String username = "drift-" + suffix;
        long userId = credentials.provisionUser(new Requests.User(username, username, "", List.of()), PASSWORD, "test");
        com.melonhub.rbac.dto.AuthorizationContracts.Role seed = grants.roles().stream().filter(role -> role.code().equals("platform.superadmin")).findFirst().orElseThrow();
        db.update("""
                INSERT INTO application_permissions (application_id, code, name, kind, sort_order, enabled)
                VALUES (?, 'drift.login', 'Drift', 'LOGIN', 0, TRUE)
                """, a1);
        long external = authorizations.permission(a1, "drift.login").orElseThrow().id();
        com.melonhub.rbac.entity.GlobalRole recorded = authorizationDao.role(seed.id()).orElseThrow();
        recorded.configure(seed.code(), seed.name(), seed.description(), true, Set.of(), Set.of(external));
        authorizationDao.save(recorded, false);

        assertThatThrownBy(() -> bootstrapFor(username, PASSWORD).run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("limited to the console");
        assertThat(grants.grants(userId)).isEmpty();
        assertThat(grants.consoleScope(userId)).isNull();
    }
}
