package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class EmptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannotIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void emptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannot() throws Exception {
        long dept = r.department(new Requests.Department("待移除", "empty-" + suffix), null, "test");
        r.user(new Requests.User("员工", "global-user-" + suffix, "", List.of(dept)), user, "test");
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(delete("/api/admin/departments/" + dept), null).andExpect(status().isConflict());
        r.user(new Requests.User("员工", "global-user-" + suffix, "", List.of()), user, "test");
        send(delete("/api/admin/departments/" + dept), null).andExpect(status().is2xxSuccessful());
        send(delete("/api/admin/applications/" + a1), null).andExpect(status().isConflict());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }
}
