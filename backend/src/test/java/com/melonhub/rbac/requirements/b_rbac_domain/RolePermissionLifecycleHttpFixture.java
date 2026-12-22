package com.melonhub.rbac.requirements.b_rbac_domain;

import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.BUTTON;
import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import java.util.*;

/** R5、R6、R34。矩阵的行是父节点，列依次为登录、菜单、页面和按钮。 */
abstract class RolePermissionLifecycleHttpFixture extends RequirementHttpSupport {
    protected static final String ROOT_CODE = "root", MENU_CODE = "menu", LEAF = "submit";
    protected static final String CHANGED = "changed";
    protected static final String MAX_CODE = "a".repeat(100), MAX_NAME = "名".repeat(100);
    protected static final String MAX_TEXT = "文".repeat(500), MAX_ROUTE = "/" + "a".repeat(499);
    protected static final String MIN_CODE = "a", MIN_NAME = "甲";
    protected static final int LAST_ORDER = Integer.MAX_VALUE;
    protected static final List<Long> BAD_IDS = List.of(-1L, 0L);
    protected static final List<PermissionKind> KINDS = List.of(PermissionKind.LOGIN, MENU, PermissionKind.PAGE, BUTTON);
    protected record ParentRow(String label, List<Integer> expected) {}
    protected static final List<ParentRow> PARENTS = List.of(
            new ParentRow("无上级", List.of(CONFLICT, BAD, BAD, BAD)),
            new ParentRow("登录",   List.of(BAD, CREATED, CREATED, BAD)),
            new ParentRow("菜单",   List.of(BAD, CREATED, CREATED, CREATED)),
            new ParentRow("页面",   List.of(BAD, CREATED, CREATED, CREATED)),
            new ParentRow("按钮",   List.of(BAD, BAD, BAD, BAD)),
            new ParentRow("异应用", List.of(BAD, BAD, BAD, BAD)),
            new ParentRow("无记录", List.of(BAD, BAD, BAD, BAD)));
    protected enum Dependency { CHILD_ROLE, ASSIGNED_ROLE, CHILD_PERMISSION, ASSIGNED_PERMISSION }
    protected static List<Dependency> references() { return List.of(Dependency.values()); }
    protected enum Duplicate { CREATE_ROLE, EDIT_ROLE, CREATE_PERMISSION, EDIT_PERMISSION }
    protected static List<Duplicate> duplicateActions() { return List.of(Duplicate.values()); }

    protected static void assertNode(com.fasterxml.jackson.databind.JsonNode saved, PermissionInput expected) {
        assertThat(saved.required("name").asText()).isEqualTo(expected.name());
        assertThat(saved.required("route").asText()).isEqualTo(expected.route());
        assertThat(saved.required("sortOrder").intValue()).isEqualTo(expected.sortOrder());
        assertThat(saved.required("parentId").asLong()).isEqualTo(expected.parentId());
    }
}
