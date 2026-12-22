package com.melonhub.rbac.requirements.b_rbac_domain;

import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_InvalidUpdatesAndMissingIdsPreserveExistingNodesAndRolesHttpTest extends RolePermissionLifecycleHttpFixture {
    @Test void invalidUpdatesAndMissingIdsPreserveExistingNodesAndRoles() throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long page = permission(a1, root, PAGE, PermissionKind.PAGE);
        long child = permission(a1, page, LEAF, PermissionKind.PAGE);
        long other = permission(a2, null, ROOT_CODE, PermissionKind.LOGIN);
        long id = role(ROLE, NONE, Set.of(page));
        var before = item(nodes(a1), page);
        var original = item(ROLES, id);
        String path = nodes(a1) + "/" + page;
        call(put(path), node(root, CHANGED, MENU, true), CONFLICT);
        call(put(path), node(page, CHANGED, PermissionKind.PAGE, true), CONFLICT);
        call(put(path), node(child, CHANGED, PermissionKind.PAGE, true), CONFLICT);
        call(put(path), node(other, CHANGED, PermissionKind.PAGE, true), BAD);
        call(put(path), node(null, CHANGED, PermissionKind.PAGE, false), BAD);
        call(delete(nodes(a2) + "/" + page), null, MISSING);
        call(put(rolePath(id)), roleBody(CHANGED, Set.of(UNKNOWN), NONE, false), MISSING);
        call(put(rolePath(id)), roleBody(CHANGED, NONE, Set.of(UNKNOWN), false), BAD);
        call(post(ROLES), roleBody(SECOND, NONE, Set.of(UNKNOWN), true), BAD);
        call(post(ROLES), roleBody(SECOND, Set.of(UNKNOWN), NONE, true), MISSING);
        for (long bad : BAD_IDS) {
            call(delete(rolePath(bad)), null, BAD);
            call(put(rolePath(bad)), roleBody(CHANGED, NONE, NONE, true), BAD);
            call(delete(nodes(a1) + "/" + bad), null, BAD);
            call(put(nodes(a1) + "/" + bad), node(root, PAGE, PermissionKind.PAGE, false), BAD);
            call(post(nodes(bad)), node(null, ROOT_CODE, PermissionKind.LOGIN, true), BAD);
        }
        assertThat(item(nodes(a1), page)).isEqualTo(before);
        assertThat(item(ROLES, id)).isEqualTo(original);
    }
}
