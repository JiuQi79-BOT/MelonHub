package com.melonhub.rbac.requirements.b_rbac_domain;

import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.BUTTON;
import static com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind.MENU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_AllParentAndChildKindsAreCheckedOnCreationHttpTest extends RolePermissionLifecycleHttpFixture {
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
}
