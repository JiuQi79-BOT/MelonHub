package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R06_DuplicateCodesDoNotSilentlyReplaceAnotherResourceHttpTest extends RolePermissionLifecycleHttpFixture {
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
}
