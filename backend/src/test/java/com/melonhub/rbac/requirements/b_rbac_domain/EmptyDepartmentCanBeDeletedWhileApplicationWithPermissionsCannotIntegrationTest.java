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

class EmptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannotIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void emptyDepartmentCanBeDeletedWhileApplicationWithPermissionsCannot() throws Exception {
        long dept = r.department(new Requests.Department(REMOVABLE_DEPARTMENT_NAME, REMOVABLE_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        r.user(new Requests.User(EMPLOYEE, GLOBAL_USER_PREFIX + suffix, EMPTY_TEXT, List.of(dept)), user, ACTOR);
        long role = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(delete(ADMIN_DEPARTMENTS + "/" + dept), null).andExpect(status().isConflict());
        r.user(new Requests.User(EMPLOYEE, GLOBAL_USER_PREFIX + suffix, EMPTY_TEXT, List.of()), user, ACTOR);
        send(delete(ADMIN_DEPARTMENTS + "/" + dept), null).andExpect(status().is2xxSuccessful());
        send(delete(ADMIN_APPLICATIONS + "/" + a1), null).andExpect(status().isConflict());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }
}
