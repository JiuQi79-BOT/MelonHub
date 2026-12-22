package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConsoleCatalogReflectsRealMenuButtonChecksAndProtectsBuiltinsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void consoleCatalogReflectsRealMenuButtonChecksAndProtectsBuiltins() throws Exception {
        long app = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        String base = authorizationApplicationPath(app);
        var catalog = mapper.readTree(send(get(base + API_CATALOG), null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(catalog.size()).isGreaterThan(BUILTIN_CATALOG_MINIMUM);
        boolean foundImport = false, foundView = false, foundDecision = false;
        for (var operation : catalog) {
            String path = operation.get("route").asText();
            var ids = operation.get("permissionIds");
            if (path.endsWith(ROLE_GRANT_IMPORT_SUFFIX)) {
                foundImport = true;
                assertThat(operation.get("allRequired").asBoolean()).isTrue();
                assertThat(Set.of(ids.get(0).asLong(), ids.get(1).asLong()))
                        .containsExactlyInAnyOrder(consolePermission(AUTHORIZATION_IMPORT_PERMISSION), consolePermission(AUTHORIZATION_ASSIGN_PERMISSION));
            } else if (path.equals(AUTHORIZED_APPLICATIONS)) {
                foundView = true;
                assertThat(ids.get(0).asLong()).isEqualTo(consolePermission(AUTHORIZATION_VIEW_PERMISSION));
            } else if (path.contains("governance") && ids.size() == 2) {
                foundDecision = true;
                assertThat(operation.get("allRequired").asBoolean()).isFalse();
            }
        }
        assertThat(foundImport && foundView && foundDecision).isTrue();
        assertThat(db.queryForObject("SELECT kind FROM application_permissions WHERE id=?", String.class,
                consolePermission(ORGANIZATION_VIEW_PERMISSION))).isEqualTo("MENU");
        assertThat(db.queryForObject("SELECT parent_id FROM application_permissions WHERE id=?", Long.class,
                consolePermission(USER_STATUS_PERMISSION))).isEqualTo(consolePermission(USERS_MENU_PERMISSION));
        send(post(base + API_CATALOG), BUILTIN_CATALOG_WRITE)
                .andExpect(status().isConflict());
        send(delete(base + "/permissions/" + consolePermission(USER_STATUS_PERMISSION)), null).andExpect(status().isConflict());
        send(patch(ADMIN_APPLICATIONS + "/" + app + STATUS), DISABLED).andExpect(status().isConflict());
        send(put(ADMIN_APPLICATIONS + "/" + app), BUILTIN_APP_RENAME)
                .andExpect(status().isConflict());
    }
}
