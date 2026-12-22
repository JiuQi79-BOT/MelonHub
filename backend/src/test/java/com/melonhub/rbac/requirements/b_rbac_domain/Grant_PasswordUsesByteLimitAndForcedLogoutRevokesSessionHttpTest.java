package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.dto.Requests;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_PasswordUsesByteLimitAndForcedLogoutRevokesSessionHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void passwordUsesByteLimitAndForcedLogoutRevokesSession() throws Exception {
        String passwordPath = USERS + "/" + user + "/identity-password";
        List<String> systems = List.of(SYSTEM + suffix);
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        call(put(grant(role(ROLE, NONE, Set.of(root)))), Map.of(), OK);
        call(put(passwordPath), new Requests.IdentityPassword(SHORT_PASSWORD), BAD);
        call(put(passwordPath), new Requests.IdentityPassword(OVER_BYTES), BAD);
        call(put(passwordPath), new Requests.IdentityPassword(EIGHT_BYTES), OK);
        String token = signIn(external, EIGHT_BYTES, systems, OK);
        call(put(passwordPath), new Requests.IdentityPassword(EXACT_BYTES), OK);
        exchange(get(SELF).header(TOKEN, token), null, UNAUTHORIZED);
        signIn(external, EIGHT_BYTES, systems, UNAUTHORIZED);
        token = signIn(external, EXACT_BYTES, systems, OK);
        call(delete(USERS + "/" + user + "/sessions"), null, OK);
        exchange(get(SELF).header(TOKEN, token), null, UNAUTHORIZED);
    }
}
