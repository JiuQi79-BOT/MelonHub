package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.dto.Requests;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_LoginRequiresAuthorizedAudienceAndEveryReadStopsAfterLogoutHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void loginRequiresAuthorizedAudienceAndEveryReadStopsAfterLogout() throws Exception {
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long page = permission(a1, root, PAGE, PermissionKind.PAGE);
        String name = PERSON + suffix;
        user = identity.provisionUser(new Requests.User(PERSON, name, "", List.of()), PASSWORD, ACTOR);
        String target = SYSTEM + suffix;
        List<String> single = List.of(target);
        signIn(name, PASSWORD, single, FORBIDDEN);
        long id = role(ROLE, NONE, Set.of(page));
        call(put(grant(id)), Map.of(), OK);
        signIn(name, PASSWORD, List.of(target, target), BAD);
        signIn(name, PASSWORD, List.of(target, OTHER_SYSTEM + suffix), FORBIDDEN);
        signIn(name, PASSWORD, List.of(ABSENT), FORBIDDEN);
        signIn(name, OVER_BYTES, single, UNAUTHORIZED);
        signIn(ABSENT, PASSWORD, single, UNAUTHORIZED);
        signIn(name, EIGHT_BYTES, single, UNAUTHORIZED);
        String token = signIn(name, PASSWORD, single, OK);
        for (String path : READ_PATHS) {
            exchange(get(path).header(TOKEN, token), null, OK);
            exchange(get(path).header(TOKEN, token).header(APPLICATION, OTHER_SYSTEM + suffix), null, UNAUTHORIZED);
        }
        exchange(post(SIGN_OUT).header(TOKEN, token), null, EMPTY);
        for (String path : READ_PATHS) exchange(get(path).header(TOKEN, token), null, UNAUTHORIZED);
    }
}
