package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.AuthUseCase;
import java.util.List;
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
abstract class R20_AdminAccountIdIntegrationFixture {
    protected static final String PASSWORD = "Admin-Id-Test-Passw0rd";

    protected static final String ACCOUNTS = "/api/admin/accounts", AUTHORIZATION = "Authorization";
    protected static final String ROOT_ROLE = "SUPER_ADMIN", AUDITOR = "AUDITOR", USERNAME_PREFIX = "id-admin-";
    protected static final String ROOT_PREFIX = "id-root-", DISPLAY_NAME = "ID 管理员", UPDATED = "已更新";
    protected static final List<Long> NON_POSITIVE_IDS = List.of(0L, -1L);
    protected static final long UNKNOWN_ID = Long.MAX_VALUE;
    protected static final int SUFFIX_LENGTH = 10;
    protected static final Requests.AccountUpdate UPDATE = new Requests.AccountUpdate(UPDATED, AUDITOR, true, null);
    protected static final Requests.PasswordReset RESET = new Requests.PasswordReset(PASSWORD);

    protected static final String MFA_RESET = "/mfa/reset", PROFILE = "/api/auth/me", LEGACY_LOGIN = "/api/auth/login";
    protected static final String UNUSED_TOTP_STEP = "UPDATE admin_accounts SET mfa_last_step=? WHERE id=?";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    @Autowired AuthUseCase auth;
    @Value("${melonhub.admin-username}") String bootstrap;

    protected void assertNumericEndpointStatus(long id, String bearer, int expected) throws Exception {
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
