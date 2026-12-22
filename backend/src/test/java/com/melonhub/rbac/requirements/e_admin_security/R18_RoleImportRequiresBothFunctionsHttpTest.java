package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportInput;
import com.melonhub.rbac.dto.AuthorizationContracts.GrantImportRow;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R18_RoleImportRequiresBothFunctionsHttpTest extends UnifiedConsoleSecurityHttpFixture {
    @Test
    void roleImportRequiresBothFunctionsOnTheCurrentUnifiedConsoleSession() throws Exception {
        String username = external + CONSOLE_SUFFIX;
        provision(username, Set.of(CONSOLE_LOGIN));
        String targetExternal = IMPORT_TARGET + suffix;
        long target = r.user(new Requests.User(PERSON, targetExternal, "", List.of()), null, ACTOR);
        String roleCode = IMPORTED_ROLE + suffix;
        long imported = role(roleCode, NONE, NONE);
        var payload = new GrantImportInput(List.of(new GrantImportRow(targetExternal, roleCode, null)));
        call(put(AUTH + "/console-operators/" + user + "/scope"), Map.of("kind", PLATFORM), EMPTY);
        String token = bearer(signIn(username, PASSWORD, null, OK));
        var request = post(IMPORT).header("Authorization", token);

        exchange(request, payload, FORBIDDEN);
        long assign = role(ASSIGN_FUNCTION + "-" + suffix, NONE, Set.of(consoleFunction(ASSIGN_FUNCTION)));
        long importRole = role(IMPORT_FUNCTION + "-" + suffix, NONE, Set.of(consoleFunction(IMPORT_FUNCTION)));
        call(put(grant(assign)), Map.of(), OK);
        exchange(request, payload, FORBIDDEN);
        call(put(grant(importRole)), Map.of(), OK);
        call(delete(grant(assign)), null, EMPTY);
        exchange(request, payload, FORBIDDEN);
        assertThat(view(AUTH + "/users/" + target + "/roles").size()).isZero();

        call(put(grant(assign)), Map.of(), OK);
        exchange(request, payload, OK);
        assertThat(view(AUTH + "/users/" + target + "/roles").get(0).required("roleId").asLong()).isEqualTo(imported);
        call(delete(grant(importRole)), null, EMPTY);
        exchange(request, payload, FORBIDDEN);
    }
}
