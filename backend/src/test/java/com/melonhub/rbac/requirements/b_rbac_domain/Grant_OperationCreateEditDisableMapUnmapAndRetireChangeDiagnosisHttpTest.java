package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_OperationCreateEditDisableMapUnmapAndRetireChangeDiagnosisHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void operationCreateEditDisableMapUnmapAndRetireChangeDiagnosis() throws Exception {
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long page = permission(a1, root, PAGE, PermissionKind.PAGE);
        long other = permission(a2, null, LOGIN, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(page));
        call(put(grant(role)), Map.of(), OK);
        String api = catalog(a1);
        String diagnosis = effective(a1).replace("/permissions", "/api-decision");
        assertDecision(diagnosis, false);
        long id = create(api, READ, CREATED);
        String item = api + "/" + id, mapping = item + "/permissions";
        call(put(item), OVERLAP, CONFLICT);
        call(put(mapping), new PermissionMapping(Set.of(other)), BAD);
        call(put(mapping), new PermissionMapping(Set.of(UNKNOWN)), BAD);
        assertDecision(diagnosis, false);
        call(put(mapping), new PermissionMapping(Set.of(page)), OK);
        assertDecision(diagnosis, true);
        call(put(item), DISABLED, OK);
        assertDecision(diagnosis, false);
        call(put(item), READ, OK);
        assertDecision(diagnosis, true);
        call(delete(item), null, CONFLICT);
        call(put(mapping), new PermissionMapping(NONE), OK);
        assertDecision(diagnosis, false);
        call(delete(item), null, EMPTY);
        call(delete(item), null, MISSING);
        call(put(item), READ, MISSING);
        for (String bad : BAD_ROUTES) {
            call(post(api), new OperationInput(OTHER, PURPOSE, Method.GET, bad, true), BAD);
        }
        call(get(diagnosis), null, BAD);
        call(get(diagnosis).param("operation", " "), null, BAD);
        call(get(diagnosis).param("operation", TOO_LONG_OPERATION), null, BAD);
        call(get(diagnosis).param("operation", MAX_OPERATION), null, OK);
    }
}
