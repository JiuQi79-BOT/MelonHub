package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_RoleInheritsTransitivelyRejectsCyclesAndCanDetachHttpTest extends RolePermissionLifecycleHttpFixture {
    @Test void roleInheritsTransitivelyRejectsCyclesAndCanDetach() throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long parent = role(ROLE, NONE, Set.of(root));
        long middle = role(SECOND, Set.of(parent), NONE);
        long child = role(LEAF, Set.of(middle), NONE);
        call(put(grant(child)), Map.of(), OK);
        assertAccess(a1, true);
        for (long cycle : List.of(parent, middle, child)) {
            call(put(rolePath(parent)), roleBody(ROLE, Set.of(cycle), Set.of(root), true), CONFLICT);
        }
        assertThat(item(ROLES, parent).required("parentIds").size()).isZero();
        call(put(rolePath(middle)), roleBody(SECOND, Set.of(parent), NONE, false), OK);
        assertAccess(a1, false);
        call(put(rolePath(middle)), roleBody(SECOND, Set.of(parent), NONE, true), OK);
        assertAccess(a1, true);
        call(put(rolePath(child)), roleBody(LEAF, NONE, NONE, true), OK);
        assertAccess(a1, false);
    }
}
