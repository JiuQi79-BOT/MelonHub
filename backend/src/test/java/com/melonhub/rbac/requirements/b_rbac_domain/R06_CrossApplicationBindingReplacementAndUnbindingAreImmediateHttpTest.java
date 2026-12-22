package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_CrossApplicationBindingReplacementAndUnbindingAreImmediateHttpTest extends RolePermissionLifecycleHttpFixture {
    @Test void crossApplicationBindingReplacementAndUnbindingAreImmediate() throws Exception {
        long p = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long q = permission(a2, null, ROOT_CODE, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(p, q));
        call(put(grant(role)), Map.of(), OK);
        assertAccess(a1, true);
        assertAccess(a2, true);
        call(put(rolePath(role)), roleBody(ROLE, NONE, Set.of(q), true), OK);
        assertAccess(a1, false);
        assertAccess(a2, true);
        call(put(rolePath(role)), roleBody(ROLE, NONE, NONE, true), OK);
        assertAccess(a1, false);
        assertAccess(a2, false);
        assertGrants(role);
    }
}
