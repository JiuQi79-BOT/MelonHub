package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R18 独立用例。 */
class R18_BuiltinRolesCannotBeChangedAndRolesInUseCannotBeDeletedIntegrationTest extends R18_AdminRoleIntegrationFixture {
    @DisplayName("R18 内置角色不可修改删除且正在使用的角色不可删除")
    @Test
    void builtinRolesCannotBeChangedAndRolesInUseCannotBeDeleted() throws Exception {
        as(root, put("/api/admin/admin-roles/ADMIN"), new Requests.AdminRoleUpdate("平台管理员", "", List.of("org.view"))).andExpect(status().isBadRequest());
        as(root, delete("/api/admin/admin-roles/AUDITOR"), null).andExpect(status().isBadRequest());
        String code = role("TEMP", List.of("org.view"));
        String user = account("temp", code, null);
        as(root, delete("/api/admin/admin-roles/" + code), null).andExpect(status().isConflict());
        as(root, delete("/api/admin/accounts/" + auth.principal(user).id()), null).andExpect(status().isOk());
        as(root, delete("/api/admin/admin-roles/" + code), null).andExpect(status().isOk());
        as(root, delete("/api/admin/admin-roles/" + code), null).andExpect(status().isNotFound());
    }
}
