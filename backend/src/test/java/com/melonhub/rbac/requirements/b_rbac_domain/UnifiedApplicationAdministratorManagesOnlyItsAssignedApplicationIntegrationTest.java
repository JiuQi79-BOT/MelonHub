package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class UnifiedApplicationAdministratorManagesOnlyItsAssignedApplicationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void unifiedApplicationAdministratorManagesOnlyItsAssignedApplication() throws Exception {
        user = identity.provisionUser(new Requests.User(APPLICATION_ADMIN_NAME, APPLICATION_ADMIN_USERNAME, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long applicationManage = db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code='application.manage'
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        long roleId = role(Set.of(applicationManage, consolePermission(ORGANIZATION_VIEW_PERMISSION)), Set.of());
        send(put(grantPath(roleId)), Map.of()).andExpect(status().isOk());
        send(put(consoleScopePath(user)), Map.of("kind", APPLICATION_SCOPE, "targetId", a1))
                .andExpect(status().isNoContent());
        MockHttpServletResponse response = send(post(CONSOLE_LOGIN), Map.of("username", APPLICATION_ADMIN_USERNAME, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        mvc.perform(get(ADMIN_USERS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(ADMIN_DEPARTMENTS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        com.melonhub.rbac.dto.Requests.Application allowed = new Requests.Application(UPDATED_APP_NAME, FIRST_APP_PREFIX + suffix, EMPTY_TEXT);
        com.melonhub.rbac.dto.Requests.Application other = new Requests.Application(CROSS_SCOPE_APP_NAME, SECOND_APP_PREFIX + suffix, EMPTY_TEXT);
        com.melonhub.rbac.dto.Requests.Application additional = new Requests.Application(NEW_APP_NAME, NEW_APP_PREFIX + suffix, EMPTY_TEXT);
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a1).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(allowed)))
                .andExpect(status().isOk());
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a2).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(other)))
                .andExpect(status().isForbidden());
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a1 + RATE_LIMIT).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(LOWER_POSITIVE_RATE)))
                .andExpect(status().isOk());
        mvc.perform(put(ADMIN_APPLICATIONS + "/" + a2 + RATE_LIMIT).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(UNLIMITED_RATE)))
                .andExpect(status().isForbidden());
        mvc.perform(get(ADMIN_APPLICATIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(a1))
                .andExpect(jsonPath("$[0].rateLimit").value(LOWER_POSITIVE_RATE.perSecond()));
        mvc.perform(patch(ADMIN_APPLICATIONS + "/" + a2 + STATUS).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(DISABLED)))
                .andExpect(status().isForbidden());
        mvc.perform(delete(ADMIN_APPLICATIONS + "/" + a2).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(post(ADMIN_APPLICATIONS).header(AUTHORIZATION_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(additional)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a1)).isEqualTo(allowed.name());
        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a2)).isEqualTo(SECOND_APP_ORIGINAL_NAME);
        assertThat(db.queryForObject("SELECT enabled FROM applications WHERE id=?", Boolean.class, a2)).isTrue();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM applications WHERE code=?", Long.class, additional.code())).isZero();
    }
}
