package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RenameAndDisableInvalidateExistingSessionsWithoutRemovingGrantsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void renameAndDisableInvalidateExistingSessionsWithoutRemovingGrants() throws Exception {
        String username = RENAMED_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(RENAMED_EMPLOYEE_NAME, username, EMPTY_TEXT, List.of(d1)), PASSWORD, ACTOR);
        long course = courseApplication();
        long login = permission(course, null, COURSE_LOGIN_PERMISSION, PermissionKind.LOGIN);
        long teacher = role(Set.of(login), Set.of());
        send(put(grantPath(teacher)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        r.user(new Requests.User(UPDATED_EMPLOYEE_NAME, username, EMPTY_TEXT, List.of(d1)), user, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isOk());
        r.user(new Requests.User(UPDATED_EMPLOYEE_NAME, username + UPDATED_USERNAME_SUFFIX, EMPTY_TEXT, List.of(d1)), user, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token)).andExpect(status().isUnauthorized());
        String next = courseToken(username + UPDATED_USERNAME_SUFFIX);
        r.userStatus(user, false, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, next)).andExpect(status().isUnauthorized());
        r.userStatus(user, true, ACTOR);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, next)).andExpect(status().isUnauthorized());
        String fresh = courseToken(username + UPDATED_USERNAME_SUFFIX);
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, fresh)).andExpect(status().isOk());
    }
}
