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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class CourseDirectoryUsesGlobalPermissionsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void courseDirectoryUsesGlobalPermissions() throws Exception {
        String username = "global-org-" + suffix;
        long department = r.department(new Requests.Department("联调组织", "global-org-" + suffix), null, "test");
        user = identity.provisionUser(new Requests.User("目录验收", username, "", List.of(department)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long directory = permission(course, login, "ORG_VIEW", PermissionKind.PAGE);
        long courseMenu = permission(course, login, "MCO", PermissionKind.MENU);
        long loginRole = role(Set.of(courseMenu), Set.of());
        long directoryRole = role(Set.of(directory), Set.of());
        send(put(grantPath(loginRole)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        String members = "/auth/departments/" + department + "/users";
        MockHttpServletRequestBuilder menu = get("/auth/permissions/MCO").header("Authorization", token);

        mvc.perform(get("/auth/departments").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        send(put(grantPath(directoryRole)), Map.of()).andExpect(status().isOk());
        mvc.perform(get("/auth/departments").header("Authorization", token).param("keyword", "global-org-" + suffix))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(department));
        mvc.perform(get(members).header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").value(username));
        mvc.perform(get("/auth/departments/" + d1 + "/users").header("Authorization", token).param("keyword", username))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get(members).header("Authorization", token).header("X-MelonHub-Application", "s1-" + suffix))
                .andExpect(status().isUnauthorized());
        send(delete(grantPath(directoryRole)), null).andExpect(status().isNoContent());
        mvc.perform(get(members).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(menu).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
    }
}
