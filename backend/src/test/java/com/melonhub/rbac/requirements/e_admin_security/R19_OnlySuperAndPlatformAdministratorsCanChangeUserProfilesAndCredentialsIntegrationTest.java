package com.melonhub.rbac.requirements.e_admin_security;

import com.melonhub.rbac.dto.Requests.IdentityLogin;
import com.melonhub.rbac.dto.Requests.IdentityPassword;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.Set;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** R19 独立用例。 */
class R19_OnlySuperAndPlatformAdministratorsCanChangeUserProfilesAndCredentialsIntegrationTest extends R19_AdminTreeIntegrationFixture {
    @DisplayName("R18/R24 仅超级管理员与平台管理员可维护用户资料和统一身份登录凭据")
    @Test
    void onlySuperAndPlatformAdministratorsCanChangeUserProfilesAndCredentials() throws Exception {
        String initial = "identity-test-password";
        String replacement = "updated-identity-test-password";
        as(top, post("/api/admin/accounts"), account("owner", "DEPARTMENT_ADMIN", "DEPARTMENT", List.of(d1)))
                .andExpect(status().isOk());
        as(top, post("/api/admin/accounts"), account("editor", departmentRole, "MANAGER", null))
                .andExpect(status().isOk());
        as(top, post("/api/admin/accounts"), account("platform", AdminPrincipal.ADMIN, "MANAGER", null))
                .andExpect(status().isOk());
        String owner = login("owner-" + s);
        String editor = login("editor-" + s);
        String platform = login("platform-" + s);
        Map<String, Object> newUser = Map.of("name", "Credential test", "externalId", "credential-" + s,
                "departmentIds", List.of(d1), "identityPassword", initial);
        as(owner, post("/api/admin/users"), newUser).andExpect(status().isForbidden());
        as(editor, post("/api/admin/users"), newUser).andExpect(status().isForbidden());
        as(owner, put("/api/admin/users/" + inD1), new Requests.User("Renamed", "one-" + s, "", List.of(d1)))
                .andExpect(status().isForbidden());
        long id = json(as(platform, post("/api/admin/users"), newUser).andExpect(status().isOk())).get("id").asLong();
        com.melonhub.rbac.dto.Requests.User profile = new Requests.User("Updated", "credential-" + s, "", List.of(d1));
        as(platform, put("/api/admin/users/" + id), profile).andExpect(status().isOk());

        IdentityLogin login = new Requests.IdentityLogin("credential-" + s, initial, List.of("course-project-management"));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(login))).andExpect(status().isForbidden());
        long course = ((Number) r.application(new Requests.Application("课程系统", "course-project-management", ""), "test").get("id")).longValue();
        long permission = authorization.savePermission(course, null, new PermissionInput(null, "login", "登录",
                PermissionKind.LOGIN, null, 0, true), "test").id();
        long roleId = authorization.saveRole(null, new RoleInput("course-" + s, "课程", "", true,
                Set.of(), Set.of(permission)), "test").id();
        authorization.grant(id, roleId, new GrantInput(null), "test");
        String oldSession = "Bearer " + json(mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(login))).andExpect(status().isOk())).get("accessToken").asText();
        IdentityPassword reset = new Requests.IdentityPassword(replacement);
        as(editor, put("/api/admin/users/" + id + "/identity-password"), reset).andExpect(status().isForbidden());
        as(owner, put("/api/admin/users/" + id + "/identity-password"), reset).andExpect(status().isForbidden());
        as(editor, post("/api/admin/users/import"), new Requests.UserImport(List.of(
                new Requests.UserImportRow("Outside", "two-" + s, "", List.of("t2-" + s)))))
                .andExpect(status().isForbidden());
        as(owner, post("/api/admin/identity/users/import"), new Requests.IdentityUserImport(List.of(
                new Requests.IdentityUserRow("Outside", "two-" + s, replacement, "", List.of(d2)))))
                .andExpect(status().isForbidden());
        as(top, post("/api/admin/admin-roles"), new Requests.AdminRoleCreate("PRIVATE_" + s.toUpperCase(Locale.ROOT),
                "私密操作", "", List.of("user.manage"))).andExpect(status().isForbidden());
        as(top, put("/api/admin/admin-roles/" + departmentRole),
                new Requests.AdminRoleUpdate("私密操作", "", List.of("user.credentials"))).andExpect(status().isForbidden());
        as(platform, put("/api/admin/users/" + id + "/identity-password"), reset).andExpect(status().isOk());
        as(oldSession, get("/auth/me"), null).andExpect(status().isUnauthorized());

        IdentityLogin newLogin = new Requests.IdentityLogin("credential-" + s, replacement, List.of("course-project-management"));
        String newSession = "Bearer " + json(mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(newLogin))).andExpect(status().isOk())).get("accessToken").asText();
        as(owner, patch("/api/admin/users/" + inBoth + "/status"), new Requests.Enabled(false)).andExpect(status().isForbidden());
        as(owner, delete("/api/admin/users/" + id), null).andExpect(status().isForbidden());
        as(owner, patch("/api/admin/users/" + id + "/status"), new Requests.Enabled(false)).andExpect(status().isOk());
        as(owner, patch("/api/admin/users/" + id + "/status"), new Requests.Enabled(true)).andExpect(status().isOk());
        as(newSession, get("/auth/me"), null).andExpect(status().isUnauthorized());
        as(top, put("/api/admin/users/" + id + "/identity-password"), new Requests.IdentityPassword(initial))
                .andExpect(status().isOk());
    }
}
