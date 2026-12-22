package com.melonhub.rbac.requirements.b_rbac_domain;

import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_PermissionCreateEditMoveDisableEnableAndDeleteHttpTest extends RolePermissionLifecycleHttpFixture {
    @Test void permissionCreateEditMoveDisableEnableAndDelete() throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long menu = permission(a1, root, MENU_CODE, MENU);
        long id = create(nodes(a1), new PermissionInput(root, MIN_CODE, MIN_NAME, PermissionKind.PAGE, "", 0, true), CREATED);
        String path = nodes(a1) + "/" + id;
        var update = new PermissionInput(menu, MAX_CODE, MAX_NAME, PermissionKind.PAGE, MAX_ROUTE, LAST_ORDER, true);
        call(put(path), update, OK);
        assertNode(item(nodes(a1), id), update);
        long role = role(ROLE, NONE, Set.of(id));
        call(put(grant(role)), Map.of(), OK);
        assertAccess(a1, true);
        call(put(path), node(menu, MAX_CODE, PermissionKind.PAGE, false), OK);
        assertAccess(a1, false);
        call(put(path), update, OK);
        assertAccess(a1, true);
        call(put(rolePath(role)), roleBody(ROLE, NONE, NONE, true), OK);
        assertAccess(a1, false);
        call(delete(path), null, EMPTY);
        assertThat(view(nodes(a1)).findValuesAsText("code")).doesNotContain(MAX_CODE);
        call(delete(path), null, MISSING);
        call(put(path), update, MISSING);
    }
}
