package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class R20_AdminAccountIdIntegrationTest extends R20_AdminAccountIdIntegrationFixture {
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
}
