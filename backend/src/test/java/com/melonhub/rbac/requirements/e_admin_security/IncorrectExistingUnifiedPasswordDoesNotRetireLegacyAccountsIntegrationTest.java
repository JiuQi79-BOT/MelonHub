package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class IncorrectExistingUnifiedPasswordDoesNotRetireLegacyAccountsIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @Test
    void incorrectExistingUnifiedPasswordDoesNotRetireLegacyAccounts() throws Exception {
        String oldSession = login(account(AdminPrincipal.SUPER_ADMIN, null));
        String username = "locked-cutover-" + suffix;
        credentials.provisionUser(new Requests.User(username, username, "", List.of()), PASSWORD, "test");

        assertThatThrownBy(() -> bootstrapFor(username, "different-test-password").run(null))
                .isInstanceOf(ApiException.class);
        mvc.perform(get("/api/admin/authorization/roles").header("Authorization", oldSession)).andExpect(status().isOk());
    }
}
