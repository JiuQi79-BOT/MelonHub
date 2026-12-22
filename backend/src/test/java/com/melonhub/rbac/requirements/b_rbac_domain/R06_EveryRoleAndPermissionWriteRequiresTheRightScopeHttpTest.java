package com.melonhub.rbac.requirements.b_rbac_domain;

import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.MENU;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_EveryRoleAndPermissionWriteRequiresTheRightScopeHttpTest extends RolePermissionLifecycleHttpFixture {
    @Test void everyRoleAndPermissionWriteRequiresTheRightScope() throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(root));
        var body = roleBody(SECOND, NONE, NONE, false);
        var permission = node(root, CHANGED, MENU, true);
        operator = login(account(AdminPrincipal.APP_ADMIN, List.of(a2)));
        call(get(ROLES), null, FORBIDDEN);
        call(post(ROLES), body, FORBIDDEN);
        call(put(rolePath(role)), body, FORBIDDEN);
        call(delete(rolePath(role)), null, FORBIDDEN);
        call(get(nodes(a1)), null, FORBIDDEN);
        call(post(nodes(a1)), permission, FORBIDDEN);
        call(put(nodes(a1) + "/" + root), permission, FORBIDDEN);
        call(delete(nodes(a1) + "/" + root), null, FORBIDDEN);
        call(put(grant(role)), Map.of(), FORBIDDEN);
        call(put(grants()), Map.of("roleIds", List.of(role)), FORBIDDEN);
        call(delete(grant(role)), null, FORBIDDEN);
        call(post(IMPORT), Map.of("grants", List.of(Map.of("externalId", external, "roleCode", ROLE))), FORBIDDEN);
    }
}
