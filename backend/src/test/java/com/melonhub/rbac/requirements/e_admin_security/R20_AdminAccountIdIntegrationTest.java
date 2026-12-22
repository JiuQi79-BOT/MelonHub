package com.melonhub.rbac.requirements.e_admin_security;

import com.fasterxml.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.security.Totp;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 验证管理员账号使用独立数字主键，并支持按主键调用管理接口。 对应需求：R20（见 doc/requirements.md）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class R20_AdminAccountIdIntegrationTest {
    private static final String PASSWORD = "Admin-Id-Test-Passw0rd";

    private static final String ACCOUNTS = "/api/admin/accounts", AUTHORIZATION = "Authorization";
    private static final String ROOT_ROLE = "SUPER_ADMIN", AUDITOR = "AUDITOR", USERNAME_PREFIX = "id-admin-";
    private static final String ROOT_PREFIX = "id-root-", DISPLAY_NAME = "ID 管理员", UPDATED = "已更新";
    private static final List<Long> NON_POSITIVE_IDS = List.of(0L, -1L);
    private static final long UNKNOWN_ID = Long.MAX_VALUE;
    private static final int SUFFIX_LENGTH = 10;
    private static final Requests.AccountUpdate UPDATE = new Requests.AccountUpdate(UPDATED, AUDITOR, true, null);
    private static final Requests.PasswordReset RESET = new Requests.PasswordReset(PASSWORD);

    private static final String MFA_RESET = "/mfa/reset", PROFILE = "/api/auth/me", LEGACY_LOGIN = "/api/auth/login";
    private static final String UNUSED_TOTP_STEP = "UPDATE admin_accounts SET mfa_last_step=? WHERE id=?";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    @Autowired AuthUseCase auth;
    @Value("${melonhub.admin-username}") String bootstrap;

    @Test
    @DisplayName("R20 管理员账号列表与数字主键接口暴露稳定 id 与 parentId")
    void accountListAndNumericEndpointExposeStableId() throws Exception {
        String suffix = Credentials.token().substring(0, SUFFIX_LENGTH);
        String operator = ROOT_PREFIX + suffix;
        String username = USERNAME_PREFIX + suffix;
        long operatorId = auth.createAccount(new Requests.Account(operator, null, ROOT_ROLE, PASSWORD, true, null),
                auth.principal(bootstrap));
        Map<String, Object> login = auth.login(new Requests.Login(operator, PASSWORD));
        assertThat(login.get("id")).isEqualTo(operatorId);
        String token = "Bearer " + login.get("token");
        mvc.perform(get("/api/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(operatorId));

        String created = mvc.perform(post(ACCOUNTS).header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("username", username, "displayName", DISPLAY_NAME,
                                "role", AUDITOR, "password", PASSWORD, "parentId", operatorId))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(created).path("id").asLong();
        assertThat(id).isPositive().isNotEqualTo(operatorId);

        String body = mvc.perform(get(ACCOUNTS).header(AUTHORIZATION, token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode account = StreamSupport.stream(mapper.readTree(body).spliterator(), false)
                .filter(row -> username.equals(row.path("username").asText())).findFirst().orElseThrow();
        assertThat(account.path("id").asLong()).isEqualTo(id);
        assertThat(account.path("parentId").asLong()).isEqualTo(operatorId);

        mvc.perform(put(ACCOUNTS + "/" + id).header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(UPDATE)))
                .andExpect(status().isOk());
        mvc.perform(put(ACCOUNTS + "/" + UNKNOWN_ID).header(AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(UPDATE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void numericMutationsValidateTheirIdsAndLeaveARecreatedAccountIndependent() throws Exception {
        String suffix = Credentials.token().substring(0, SUFFIX_LENGTH);
        String operator = ROOT_PREFIX + suffix;
        String name = USERNAME_PREFIX + suffix;
        auth.createAccount(new Requests.Account(operator, null, ROOT_ROLE, PASSWORD, true, null), auth.principal(bootstrap));
        var principal = auth.principal(operator);
        String bearer = "Bearer " + auth.login(new Requests.Login(operator, PASSWORD)).get("token");
        long oldId = auth.createAccount(new Requests.Account(name, null, AUDITOR, PASSWORD, true, null), principal);

        for (long invalidId : NON_POSITIVE_IDS) assertNumericEndpointStatus(invalidId, bearer, 400);
        assertNumericEndpointStatus(UNKNOWN_ID, bearer, 404);
        mvc.perform(delete(ACCOUNTS + "/" + oldId).header(AUTHORIZATION, bearer)).andExpect(status().isOk());
        long replacement = auth.createAccount(new Requests.Account(name, null, AUDITOR, PASSWORD, true, null), principal);
        assertThat(replacement).isPositive().isNotEqualTo(oldId);
        assertNumericEndpointStatus(oldId, bearer, 404);
        assertThat(auth.login(new Requests.Login(name, PASSWORD)).get("id")).isEqualTo(replacement);
    }

    @Test
    void resetsEnrolledMfaByNumericIdAndRevokesThePreviousSession() throws Exception {
        String suffix = Credentials.token().substring(0, SUFFIX_LENGTH);
        String operator = ROOT_PREFIX + suffix;
        String username = USERNAME_PREFIX + suffix;
        auth.createAccount(new Requests.Account(operator, null, ROOT_ROLE, PASSWORD, true, null), auth.principal(bootstrap));
        var principal = auth.principal(operator);
        long id = auth.createAccount(new Requests.Account(username, DISPLAY_NAME, AUDITOR, PASSWORD, true, null), principal);
        String operatorToken = "Bearer " + auth.login(new Requests.Login(operator, PASSWORD)).get("token");
        var subject = auth.principal(username);
        String secret = (String) auth.setupMfa(subject).get("secret");
        auth.confirmMfa(subject, Totp.codeAt(secret, Totp.currentStep()));
        long step = Totp.currentStep();
        db.update(UNUSED_TOTP_STEP, step - 1, id);
        var session = auth.login(new Requests.Login(username, PASSWORD, Totp.codeAt(secret, step)));
        String subjectToken = "Bearer " + session.get("token");
        mvc.perform(get(PROFILE).header(AUTHORIZATION, subjectToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mfaEnabled").value(true));
        mvc.perform(post(ACCOUNTS + "/" + id + MFA_RESET).header(AUTHORIZATION, subjectToken))
                .andExpect(status().isForbidden());
        mvc.perform(post(ACCOUNTS + "/" + id + MFA_RESET).header(AUTHORIZATION, operatorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
        mvc.perform(get(PROFILE).header(AUTHORIZATION, subjectToken)).andExpect(status().isUnauthorized());
        mvc.perform(post(LEGACY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(new Requests.Login(username, PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    private void assertNumericEndpointStatus(long id, String bearer, int expected) throws Exception {
        String account = ACCOUNTS + "/" + id;
        mvc.perform(put(account).header(AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(UPDATE))).andExpect(status().is(expected));
        mvc.perform(put(account + "/password").header(AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(RESET))).andExpect(status().is(expected));
        mvc.perform(post(account + "/unlock").header(AUTHORIZATION, bearer)).andExpect(status().is(expected));
        mvc.perform(post(account + "/mfa/reset").header(AUTHORIZATION, bearer)).andExpect(status().is(expected));
        mvc.perform(delete(account).header(AUTHORIZATION, bearer)).andExpect(status().is(expected));
    }
}
