package com.melonhub.rbac.requirements.b_rbac_domain;

import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.BUTTON;
import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** R5、R6、R34。矩阵的行是父节点，列依次为登录、菜单、页面和按钮。 */
class RolePermissionLifecycleHttpTest extends RequirementHttpSupport {
    private static final String ROOT_CODE = "root", MENU_CODE = "menu", LEAF = "submit";
    private static final String CHANGED = "changed";
    private static final String MAX_CODE = "a".repeat(100), MAX_NAME = "名".repeat(100);
    private static final String MAX_TEXT = "文".repeat(500), MAX_ROUTE = "/" + "a".repeat(499);
    private static final String MIN_CODE = "a", MIN_NAME = "甲";
    private static final int LAST_ORDER = Integer.MAX_VALUE;
    private static final List<Long> BAD_IDS = List.of(-1L, 0L);
    private static final List<PermissionKind> KINDS = List.of(PermissionKind.LOGIN, MENU, PermissionKind.PAGE, BUTTON);
    private record ParentRow(String label, List<Integer> expected) {}
    private static final List<ParentRow> PARENTS = List.of(
            new ParentRow("无上级", List.of(CONFLICT, BAD, BAD, BAD)),
            new ParentRow("登录",   List.of(BAD, CREATED, CREATED, BAD)),
            new ParentRow("菜单",   List.of(BAD, CREATED, CREATED, CREATED)),
            new ParentRow("页面",   List.of(BAD, CREATED, CREATED, CREATED)),
            new ParentRow("按钮",   List.of(BAD, BAD, BAD, BAD)),
            new ParentRow("异应用", List.of(BAD, BAD, BAD, BAD)),
            new ParentRow("无记录", List.of(BAD, BAD, BAD, BAD)));
    private enum Dependency { CHILD_ROLE, ASSIGNED_ROLE, CHILD_PERMISSION, ASSIGNED_PERMISSION }
    private static List<Dependency> references() { return List.of(Dependency.values()); }
    private enum Duplicate { CREATE_ROLE, EDIT_ROLE, CREATE_PERMISSION, EDIT_PERMISSION }
    private static List<Duplicate> duplicateActions() { return List.of(Duplicate.values()); }

    @Test void roleCreateEditDisableEnableAndDelete() throws Exception {
        long id = create(ROLES, new RoleInput(MIN_CODE, MIN_NAME, "", true, NONE, NONE), CREATED);
        assertThat(item(ROLES, id).required("enabled").asBoolean()).isTrue();
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        String path = rolePath(id);
        var update = new RoleInput(MAX_CODE, MAX_NAME, MAX_TEXT, true, NONE, Set.of(root));
        call(put(path), update, OK);
        var saved = item(ROLES, id);
        assertThat(saved.required("code").asText()).isEqualTo(MAX_CODE);
        assertThat(saved.required("name").asText()).isEqualTo(MAX_NAME);
        assertThat(saved.required("description").asText()).isEqualTo(MAX_TEXT);
        call(put(grant(id)), Map.of(), OK);
        assertAccess(a1, true);
        call(put(path), roleBody(CHANGED, NONE, Set.of(root), false), OK);
        assertThat(item(ROLES, id).required("enabled").asBoolean()).isFalse();
        assertAccess(a1, false);
        call(put(grant(id)), Map.of(), CONFLICT);
        call(put(path), update, OK);
        assertAccess(a1, true);
        call(delete(grant(id)), null, EMPTY);
        call(delete(path), null, EMPTY);
        assertThat(view(ROLES).findValuesAsText("code")).doesNotContain(MAX_CODE);
        call(delete(path), null, MISSING);
        call(put(path), update, MISSING);
    }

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

    @Test void allParentAndChildKindsAreCheckedOnCreation() throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        long menu = permission(a1, root, MENU_CODE, MENU);
        long page = permission(a1, menu, PAGE, PermissionKind.PAGE);
        long button = permission(a1, page, ACTION, BUTTON);
        long other = permission(a2, null, ROOT_CODE, PermissionKind.LOGIN);
        List<Long> parentIds = Arrays.asList(null, root, menu, page, button, other, UNKNOWN);
        int expectedCount = view(nodes(a1)).size();
        for (int i = 0; i < parentIds.size(); i++) {
            ParentRow row = PARENTS.get(i);
            for (int k = 0; k < KINDS.size(); k++) {
                var body = node(parentIds.get(i), LEAF + i + k, KINDS.get(k), true);
                int expected = row.expected().get(k);
                var response = call(post(nodes(a1)), body, expected);
                if (expected == CREATED) {
                    expectedCount++;
                    assertThat(response.required("kind").asText()).as(row.label()).isEqualTo(KINDS.get(k).name());
                }
            }
        }
        assertThat(view(nodes(a1)).size()).isEqualTo(expectedCount);
    }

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

    @ParameterizedTest @MethodSource("duplicateActions")
    void duplicateCodesDoNotSilentlyReplaceAnotherResource(Duplicate duplicate) throws Exception {
        long root = permission(a1, null, ROOT_CODE, PermissionKind.LOGIN);
        permission(a1, root, PAGE, PermissionKind.PAGE);
        role(ROLE, NONE, NONE);
        var roleInput = roleBody(ROLE, NONE, NONE, true);
        var nodeInput = node(root, PAGE, PermissionKind.PAGE, true);
        switch (duplicate) {
            case CREATE_ROLE -> call(post(ROLES), roleInput, CONFLICT);
            case EDIT_ROLE -> call(put(rolePath(role(SECOND, NONE, NONE))), roleInput, CONFLICT);
            case CREATE_PERMISSION -> call(post(nodes(a1)), nodeInput, CONFLICT);
            case EDIT_PERMISSION -> call(put(nodes(a1) + "/" + permission(a1, root, LEAF, PermissionKind.PAGE)), nodeInput, CONFLICT);
        }
    }

    private static void assertNode(com.fasterxml.jackson.databind.JsonNode saved, PermissionInput expected) {
        assertThat(saved.required("name").asText()).isEqualTo(expected.name());
        assertThat(saved.required("route").asText()).isEqualTo(expected.route());
        assertThat(saved.required("sortOrder").intValue()).isEqualTo(expected.sortOrder());
        assertThat(saved.required("parentId").asLong()).isEqualTo(expected.parentId());
    }
}
