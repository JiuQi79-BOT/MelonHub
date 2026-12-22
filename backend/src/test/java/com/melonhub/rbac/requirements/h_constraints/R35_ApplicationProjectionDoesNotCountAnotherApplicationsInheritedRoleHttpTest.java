package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import java.util.*;
import org.junit.jupiter.api.Test;

class R35_ApplicationProjectionDoesNotCountAnotherApplicationsInheritedRoleHttpTest extends ConstraintMatrixHttpFixture {
    @Test void applicationProjectionDoesNotCountAnotherApplicationsInheritedRole() throws Exception {
        long local = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long other = permission(a2, null, LOGIN, PermissionKind.LOGIN);
        long first = role(ROLE, NONE, Set.of(local));
        long second = role(SECOND, NONE, Set.of(other));
        long child = role(THIRD, Set.of(second), NONE);
        long rule = create(RULES, body(USERS_SCOPE, CARD, Map.of("applicationId", a1, MAX, 0)), CREATED);
        call(put(grant(child)), Map.of(), OK);
        call(put(grant(first)), Map.of(), CONFLICT);
        assertGrants(child);
        assertThat(call(get(STATUS).param("userId", ""+user).param("applicationId", ""+a2), null, OK)
                .required("violations").size()).isZero();
        call(put(RULES + "/" + rule), body(USERS_SCOPE, CARD, Map.of("applicationId", a2, MAX, 0)), OK);
        assertThat(call(get(STATUS).param("userId", ""+user), null, OK).required("violations").size()).isOne();
        call(put(RULES + "/" + rule + SWITCH), Map.of("enabled", false), OK);
        assertThat(call(get(STATUS).param("userId", ""+user), null, OK).required("violations").size()).isZero();
    }
}
