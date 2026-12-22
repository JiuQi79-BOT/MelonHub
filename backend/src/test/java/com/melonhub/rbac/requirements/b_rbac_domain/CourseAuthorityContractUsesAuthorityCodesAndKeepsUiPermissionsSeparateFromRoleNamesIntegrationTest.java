package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;
import com.melonhub.rbac.service.port.constraint.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class CourseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNamesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void courseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNames() throws Exception {
        String username = "course-contract-" + suffix;
        user = identity.provisionUser(new Requests.User("课程契约用户", username, "", List.of()), PASSWORD, "test");
        long course = ((Number) r.application(new Requests.Application("课程系统", "course-project-management", ""), "test")
                .get("id")).longValue();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long uiMenu = permission(course, login, "MCO", PermissionKind.MENU);
        long authority = permission(course, login, "TC", PermissionKind.PAGE);
        String catalogPath = AUTHORIZATION + "/applications/" + course + "/api-catalog";
        MockHttpServletResponse operationResponse = send(post(catalogPath), new OperationInput("createTerm", "新增学期",
                Method.POST, "/terms", true, "TC")).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(operationResponse.getContentAsByteArray()).get("id").asLong();
        String mappingPath = catalogPath + "/" + operation + "/permissions";
        send(put(mappingPath), new PermissionMapping(Set.of(authority))).andExpect(status().isOk());
        long adminRole = db.queryForObject("SELECT id FROM global_roles WHERE code='course.admin'", Long.class);
        RoleInput role = new RoleInput("course.admin", "课程系统管理员", "测试角色", true, Set.of(), Set.of(login, uiMenu, authority));
        send(put(AUTHORIZATION + "/roles/" + adminRole), role).andExpect(status().isOk());
        send(put(grantPath(adminRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder loginRequest = post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("course-project-management"))));
        MockHttpServletResponse response = mvc.perform(loginRequest).andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        MockHttpServletResponse identityResponse = mvc.perform(get("/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse();
        Map<String, Object> identityBody = mapper.readValue(identityResponse.getContentAsByteArray(),
                new com.fasterxml.jackson.core.type.TypeReference<>() { });
        assertThat(identityBody.get("roles")).isEqualTo(List.of("course.admin"));
        assertThat(identityBody.get("permissions")).isEqualTo(List.of("MCO"));
        mvc.perform(get("/auth/api-permissions").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value("TC"));
        mvc.perform(get("/auth/api-permissions/TC").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get("/auth/api-permissions/MCO").header("Authorization", token))
                .andExpect(status().isNotFound());
        send(put(mappingPath), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get("/auth/api-permissions").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        mvc.perform(get("/auth/api-permissions/TC").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    }
}
