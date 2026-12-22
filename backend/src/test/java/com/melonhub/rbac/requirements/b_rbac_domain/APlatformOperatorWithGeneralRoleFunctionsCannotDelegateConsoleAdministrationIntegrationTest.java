package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class APlatformOperatorWithGeneralRoleFunctionsCannotDelegateConsoleAdministrationIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void aPlatformOperatorWithGeneralRoleFunctionsCannotDelegateConsoleAdministration() throws Exception {
        long console = db.queryForObject("SELECT id FROM applications WHERE code=?", Long.class,
                ConsoleIdentityUseCase.APPLICATION_CODE);
        long manageAccounts = db.queryForObject("SELECT id FROM application_permissions WHERE application_id=? AND code=?",
                Long.class, console, MANAGE_CREDENTIALS_PERMISSION);
        long parent = role(Set.of(manageAccounts), Set.of());
        long inherited = role(Set.of(buttonOne), Set.of(parent));
        String limitedOperator = login(account(AdminPrincipal.ADMIN, null));
        RoleInput mutation = new RoleInput(DELEGATION_ATTEMPT_PREFIX + suffix, DELEGATED_ADMIN_ROLE_NAME, EMPTY_TEXT, true, Set.of(parent), Set.of(buttonOne));
        mvc.perform(post(ROLES).header(AUTHORIZATION_HEADER, limitedOperator)
                .contentType(MediaType.APPLICATION_JSON).content(json(mutation))).andExpect(status().isForbidden());
        mvc.perform(put(grantPath(inherited)).header(AUTHORIZATION_HEADER, limitedOperator)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        send(get(grantsPath()), null).andExpect(jsonPath("$").isEmpty());
    }
}
