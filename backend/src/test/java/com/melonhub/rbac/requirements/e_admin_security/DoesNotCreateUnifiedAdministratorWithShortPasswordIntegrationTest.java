package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class DoesNotCreateUnifiedAdministratorWithShortPasswordIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @Test
    void doesNotCreateUnifiedAdministratorWithShortPassword() {
        String username = "weak-bootstrap-" + suffix;

        assertThatThrownBy(() -> bootstrapFor(username, "short").run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("at least 12 characters");
        assertThat(identity.userByExternalId(username)).isEmpty();
    }
}
