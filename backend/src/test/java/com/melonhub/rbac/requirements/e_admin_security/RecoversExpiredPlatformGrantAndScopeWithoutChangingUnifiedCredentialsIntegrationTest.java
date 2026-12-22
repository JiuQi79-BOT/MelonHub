package com.melonhub.rbac.requirements.e_admin_security;

import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
class RecoversExpiredPlatformGrantAndScopeWithoutChangingUnifiedCredentialsIntegrationTest extends UnifiedConsoleBootstrapIntegrationFixture {
    @Test
    void recoversExpiredPlatformGrantAndScopeWithoutChangingUnifiedCredentials() throws Exception {
        String username = "recovery-" + suffix;
        long userId = credentials.provisionUser(new Requests.User(username, username, "", List.of()), PASSWORD, "test");
        long roleId = grants.roles().stream().filter(role -> role.code().equals("platform.superadmin")).findFirst().orElseThrow().id();
        com.melonhub.rbac.entity.GlobalRoleGrant expired = new com.melonhub.rbac.entity.GlobalRoleGrant(userId, roleId);
        expired.grant("test", java.time.Instant.now().minusSeconds(86400));
        authorizationDao.save(expired, true);
        String originalHash = identity.credential(username).orElseThrow().passwordHash();
        MockHttpServletRequestBuilder login = post("/api/auth/console/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", PASSWORD)));
        mvc.perform(login).andExpect(status().isForbidden());

        bootstrapFor(username, PASSWORD).run(null);

        assertThat(grants.grants(userId)).singleElement().satisfies(grant -> assertThat(grant.expiresAt()).isNull());
        assertThat(identity.credential(username).orElseThrow().passwordHash()).isEqualTo(originalHash);
        MockHttpServletResponse response = mvc.perform(login).andExpect(status().isOk()).andReturn().getResponse();
        String bearer = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/api/auth/console/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allDepartments").value(true))
                .andExpect(jsonPath("$.allApplications").value(true));
        mvc.perform(get("/api/admin/authorization/roles").header("Authorization", bearer)).andExpect(status().isOk());
    }
}
