package com.melonhub.rbac.requirements.e_admin_security;

import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
class VerifiedUnifiedAdministratorReplacesLegacySessionsIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @Test
    void verifiedUnifiedAdministratorReplacesLegacySessions() throws Exception {
        String oldSession = login(account(AdminPrincipal.SUPER_ADMIN, null));
        String username = "cutover-" + suffix;
        bootstrapFor(username, PASSWORD).run(null);

        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_accounts WHERE enabled = true", Long.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_sessions", Long.class)).isZero();
        mvc.perform(get("/api/admin/authorization/roles").header("Authorization", oldSession))
                .andExpect(status().isUnauthorized());
        MockHttpServletResponse reply = mvc.perform(post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse();
        String bearer = "Bearer " + mapper.readTree(reply.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/api/auth/console/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.allDepartments").value(true)).andExpect(jsonPath("$.allApplications").value(true));
        mvc.perform(get("/api/admin/authorization/roles").header("Authorization", bearer)).andExpect(status().isOk());
    }
}
