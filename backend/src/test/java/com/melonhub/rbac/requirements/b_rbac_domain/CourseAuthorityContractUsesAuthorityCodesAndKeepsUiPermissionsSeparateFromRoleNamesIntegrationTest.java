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
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class CourseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNamesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void courseAuthorityContractUsesAuthorityCodesAndKeepsUiPermissionsSeparateFromRoleNames() throws Exception {
        String username = COURSE_CONTRACT_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(COURSE_CONTRACT_USER_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long course = ((Number) r.application(new Requests.Application(COURSE_APP_NAME, COURSE_APP_CODE, EMPTY_TEXT), ACTOR)
                .get("id")).longValue();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long uiMenu = permission(course, login, COURSE_MENU_PERMISSION, PermissionKind.MENU);
        long authority = permission(course, login, CREATE_TERM_AUTHORITY, PermissionKind.PAGE);
        String catalogPath = catalogPath(course);
        MockHttpServletResponse operationResponse = send(post(catalogPath), CREATE_TERM).andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(operationResponse.getContentAsByteArray()).get("id").asLong();
        String mappingPath = catalogPath + "/" + operation + PERMISSION_RESOURCES;
        send(put(mappingPath), new PermissionMapping(Set.of(authority))).andExpect(status().isOk());
        long adminRole = db.queryForObject("SELECT id FROM global_roles WHERE code='course.admin'", Long.class);
        RoleInput role = new RoleInput(COURSE_ADMIN_ROLE_CODE, COURSE_ADMIN_ROLE_NAME, COURSE_ADMIN_ROLE_DESCRIPTION, true, Set.of(), Set.of(login, uiMenu, authority));
        send(put(ROLES + "/" + adminRole), role).andExpect(status().isOk());
        send(put(grantPath(adminRole)), Map.of()).andExpect(status().isOk());

        MockHttpServletRequestBuilder loginRequest = post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(COURSE_APP_CODE))));
        MockHttpServletResponse response = mvc.perform(loginRequest).andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(response.getContentAsByteArray()).get("accessToken").asText();

        MockHttpServletResponse identityResponse = mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andReturn().getResponse();
        Map<String, Object> identityBody = mapper.readValue(identityResponse.getContentAsByteArray(),
                new com.fasterxml.jackson.core.type.TypeReference<>() { });
        assertThat(identityBody.get("roles")).isEqualTo(List.of(COURSE_ADMIN_ROLE_CODE));
        assertThat(identityBody.get("permissions")).isEqualTo(List.of(COURSE_MENU_PERMISSION));
        mvc.perform(get(IDENTITY_API_PERMISSIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value(CREATE_TERM_AUTHORITY));
        mvc.perform(get(IDENTITY_API_PERMISSIONS + "/" + CREATE_TERM_AUTHORITY).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(IDENTITY_API_PERMISSIONS + "/" + COURSE_MENU_PERMISSION).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isNotFound());
        send(put(mappingPath), new PermissionMapping(Set.of())).andExpect(status().isOk());
        mvc.perform(get(IDENTITY_API_PERMISSIONS).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        mvc.perform(get(IDENTITY_API_PERMISSIONS + "/" + CREATE_TERM_AUTHORITY).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    }
}
