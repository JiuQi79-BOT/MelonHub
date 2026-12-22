package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class R06_RoleCreateEditDisableEnableAndDeleteHttpTest extends RolePermissionLifecycleHttpFixture {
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
}
