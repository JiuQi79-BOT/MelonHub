package com.melonhub.rbac.requirements.e_admin_security;

import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.config.UnifiedConsoleBootstrap;
import com.melonhub.rbac.dao.AuthorizationDao;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeInput;
import com.melonhub.rbac.dto.AuthorizationContracts.ConsoleScopeKind;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.authorization.AuthorizationUseCase;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 核对新统一管理员可用之后才结束旧管理员会话。所有身份数据在测试事务中回滚。 */
class UnifiedConsoleBootstrapIntegrationTest extends SecurityIntegrationSupport {
    private static final List<String> RECOVERY_LOSS_MUTATIONS = List.of("scope", "expiry", "disable", "delete", "revoke");

    static List<String> recoveryLossMutations() {
        return RECOVERY_LOSS_MUTATIONS;
    }

    @Autowired IdentityDao identity;
    @Autowired AuthorizationDao authorizations;
    @Autowired IdentityUseCase credentials;
    @Autowired AuthorizationUseCase grants;
    @Autowired ConsoleIdentityUseCase console;
    @Autowired PasswordEncoder passwords;
    @Autowired RbacDao users;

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

    @Test
    void incorrectExistingUnifiedPasswordDoesNotRetireLegacyAccounts() throws Exception {
        String oldSession = login(account(AdminPrincipal.SUPER_ADMIN, null));
        String username = "locked-cutover-" + suffix;
        credentials.provisionUser(new Requests.User(username, username, "", List.of()), PASSWORD, "test");

        assertThatThrownBy(() -> bootstrapFor(username, "different-test-password").run(null))
                .isInstanceOf(ApiException.class);
        mvc.perform(get("/api/admin/authorization/roles").header("Authorization", oldSession)).andExpect(status().isOk());
    }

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
        var drift = authorizations.role(seed.id()).orElseThrow();
        drift.configure(seed.code(), seed.name(), seed.description(), true, Set.of(), Set.of(external));
        authorizations.save(drift, false);

        assertThatThrownBy(() -> bootstrapFor(username, PASSWORD).run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("limited to the console");
        assertThat(grants.grants(userId)).isEmpty();
        assertThat(grants.consoleScope(userId)).isNull();
    }

    @Test
    void doesNotCreateUnifiedAdministratorWithShortPassword() {
        String username = "weak-bootstrap-" + suffix;

        assertThatThrownBy(() -> bootstrapFor(username, "short").run(null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("at least 12 characters");
        assertThat(identity.userByExternalId(username)).isEmpty();
    }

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

    private UnifiedConsoleBootstrap bootstrapFor(String username, String password) {
        return new UnifiedConsoleBootstrap(username, password, identity, authorizations, grants, console, r, passwords, authDao, users);
    }

    @org.springframework.beans.factory.annotation.Autowired private com.melonhub.rbac.dao.AuthorizationDao authorizationDao;
}
