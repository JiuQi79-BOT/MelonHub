package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R06_CannotDeleteReferencedResourceHttpTest extends RolePermissionLifecycleHttpFixture {
    @ParameterizedTest @MethodSource("references")
    void cannotDeleteReferencedResource(Dependency reference) throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long node = permission(a1, root, PAGE, PermissionKind.PAGE);
        long role = role(ROLE, NONE, Set.of(node));
        String target = switch (reference) {
            case CHILD_ROLE -> {
                role(SECOND, Set.of(role), NONE);
                yield rolePath(role);
            }
            case ASSIGNED_ROLE -> {
                call(put(grant(role)), Map.of(), OK);
                yield rolePath(role);
            }
            case CHILD_PERMISSION -> nodes(a1) + "/" + root;
            case ASSIGNED_PERMISSION -> nodes(a1) + "/" + node;
        };
        call(delete(target), null, CONFLICT);
    }
}
