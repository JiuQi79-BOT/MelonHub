package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;
import com.melonhub.rbac.service.port.constraint.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class UnifiedApplicationAdministratorManagesOnlyItsAssignedApplicationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void unifiedApplicationAdministratorManagesOnlyItsAssignedApplication() throws Exception {
        String username = "验收软件.admin";
        user = identity.provisionUser(new Requests.User("软件管理员", username, "", List.of()), PASSWORD, "test");
        long applicationManage = db.queryForObject("""
                SELECT p.id FROM application_permissions p JOIN applications a ON a.id=p.application_id
                WHERE a.code=? AND p.code='application.manage'
                """, Long.class, ConsoleIdentityUseCase.APPLICATION_CODE);
        long roleId = role(Set.of(applicationManage), Set.of());
        send(put(grantPath(roleId)), Map.of()).andExpect(status().isOk());
        send(put(AUTHORIZATION + "/console-operators/" + user + "/scope"), Map.of("kind", "APPLICATION", "targetId", a1))
                .andExpect(status().isNoContent());
        MockHttpServletResponse response = send(post("/api/auth/console/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        String applications = "/api/admin/applications";
        com.melonhub.rbac.dto.Requests.Application allowed = new Requests.Application("已更新的软件", "s1-" + suffix, "");
        com.melonhub.rbac.dto.Requests.Application other = new Requests.Application("越界的名称", "s2-" + suffix, "");
        com.melonhub.rbac.dto.Requests.Application additional = new Requests.Application("新增软件", "scope-test-" + suffix, "");
        mvc.perform(put(applications + "/" + a1).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(allowed)))
                .andExpect(status().isOk());
        mvc.perform(put(applications + "/" + a2).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(other)))
                .andExpect(status().isForbidden());
        mvc.perform(patch(applications + "/" + a2 + "/status").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(new Requests.Enabled(false))))
                .andExpect(status().isForbidden());
        mvc.perform(delete(applications + "/" + a2).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(post(applications).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(additional)))
                .andExpect(status().isForbidden());

        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a1)).isEqualTo(allowed.name());
        assertThat(db.queryForObject("SELECT name FROM applications WHERE id=?", String.class, a2)).isEqualTo("SecTwo");
        assertThat(db.queryForObject("SELECT enabled FROM applications WHERE id=?", Boolean.class, a2)).isTrue();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM applications WHERE code=?", Long.class, additional.code())).isZero();
    }
}
