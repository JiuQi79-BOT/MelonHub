package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class R01_R04_ApplicationWithDependenciesCannotBeDeletedIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R3 应用分别被权限树和 API 目录阻止删除，解除关联后可删除")
    @ParameterizedTest
    @EnumSource(DeleteDependency.class)
    void applicationWithDependenciesCannotBeDeleted(DeleteDependency dependency) throws Exception {
        String ownerPath;
        long id;
        if (dependency == DeleteDependency.PERMISSION) {
            ownerPath = nodes(a1);
            id = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        } else {
            ownerPath = catalog(a1);
            id = create(ownerPath, CATALOG_ENTRY, CREATED);
        }
        call(delete(appPath(a1)), null, CONFLICT);
        assertThat(item(APPS, a1).path("id").asLong()).isEqualTo(a1);
        call(delete(ownerPath + "/" + id), null, EMPTY);
        call(delete(appPath(a1)), null, OK);
    }
}
