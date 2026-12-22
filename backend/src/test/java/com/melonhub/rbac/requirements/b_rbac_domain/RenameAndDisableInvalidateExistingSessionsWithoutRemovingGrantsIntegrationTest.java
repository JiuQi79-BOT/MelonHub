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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class RenameAndDisableInvalidateExistingSessionsWithoutRemovingGrantsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void renameAndDisableInvalidateExistingSessionsWithoutRemovingGrants() throws Exception {
        String username = "rename-" + suffix;
        user = identity.provisionUser(new Requests.User("课程员工", username, "", List.of(d1)), PASSWORD, "test");
        long course = courseApplication();
        long login = permission(course, null, "course.login", PermissionKind.LOGIN);
        long teacher = role(Set.of(login), Set.of());
        send(put(grantPath(teacher)), Map.of()).andExpect(status().isOk());
        String token = courseToken(username);
        r.user(new Requests.User("新姓名", username, "", List.of(d1)), user, "test");
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk());
        r.user(new Requests.User("新姓名", username + "-new", "", List.of(d1)), user, "test");
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        String next = courseToken(username + "-new");
        r.userStatus(user, false, "test");
        mvc.perform(get("/auth/me").header("Authorization", next)).andExpect(status().isUnauthorized());
        r.userStatus(user, true, "test");
        mvc.perform(get("/auth/me").header("Authorization", next)).andExpect(status().isUnauthorized());
        String fresh = courseToken(username + "-new");
        mvc.perform(get("/auth/me").header("Authorization", fresh)).andExpect(status().isOk());
    }
}
