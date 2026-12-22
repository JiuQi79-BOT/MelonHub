package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class CourseDirectoryUsesGlobalPermissionsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void courseDirectoryUsesGlobalPermissions() throws Exception {
        String username = DIRECTORY_FIXTURE_PREFIX + suffix;
        long department = r.department(new Requests.Department(DIRECTORY_DEPARTMENT_NAME, DIRECTORY_FIXTURE_PREFIX + suffix), null, ACTOR);
        user = identity.provisionUser(new Requests.User(DIRECTORY_USER_NAME, username, EMPTY_TEXT, List.of(department)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long directory = permission(course, login, COURSE_DIRECTORY_PERMISSION, PermissionKind.PAGE);
        long courseMenu = permission(course, login, COURSE_MENU_PERMISSION, PermissionKind.MENU);
        long loginRole = role(Set.of(courseMenu), Set.of());
        long directoryRole = role(Set.of(directory), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String members = IDENTITY_DEPARTMENTS + "/" + department + "/users";
        MockHttpServletRequestBuilder menu = get(IDENTITY_PERMISSIONS + "/" + COURSE_MENU_PERMISSION).header(AUTHORIZATION_HEADER, token);

        mvc.perform(get(IDENTITY_DEPARTMENTS).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        send(put(grantPath(directoryRole)), Map.of()).andExpect(status().isOk());
        mvc.perform(get(IDENTITY_DEPARTMENTS).header(AUTHORIZATION_HEADER, token).param("keyword", DIRECTORY_FIXTURE_PREFIX + suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(department));
        mvc.perform(get(members).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(username));
        mvc.perform(get(IDENTITY_DEPARTMENTS + "/" + d1 + "/users").header(AUTHORIZATION_HEADER, token).param("keyword", username))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(members).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                .andExpect(status().isUnauthorized());
        send(delete(grantPath(directoryRole)), null).andExpect(status().isNoContent());
        mvc.perform(get(members).header(AUTHORIZATION_HEADER, token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
    }
}
