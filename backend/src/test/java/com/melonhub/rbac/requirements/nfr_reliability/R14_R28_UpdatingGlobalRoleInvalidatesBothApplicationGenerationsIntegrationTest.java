package com.melonhub.rbac.requirements.nfr_reliability;

import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R14、R28 独立用例。 */
class R14_R28_UpdatingGlobalRoleInvalidatesBothApplicationGenerationsIntegrationTest extends R14_R28_PermissionCacheIntegrationFixture {
    @DisplayName("R28 修改全局角色使所有受影响应用进入新缓存代")
    @Test
    void updatingGlobalRoleInvalidatesBothApplicationGenerations() {
        Map<String, Object> second = r.application(new Requests.Application("Second Cache App", "second-" + external, ""), ACTOR);
        long secondApp = ((Number) second.get("id")).longValue();
        String secondKey = (String) second.get("apiKey");
        Long roleId = null;
        try {
            PermissionInput login = new PermissionInput(null, "login", "登录", PermissionKind.LOGIN, null, 0, true);
            long firstPermission = authorization.savePermission(a1, null, login, ACTOR).id();
            long secondPermission = authorization.savePermission(secondApp, null, login, ACTOR).id();
            String code = "global-" + external;
            Set<Long> permissions = Set.of(firstPermission, secondPermission);
            roleId = authorization.saveRole(null, new RoleInput(code, "跨应用岗位", "", true, Set.of(), permissions), ACTOR).id();

            auth.application(key);
            auth.application(secondKey);
            // 首次读写入密钥索引，第二次读才填充密钥判定缓存。
            auth.application(key);
            auth.application(secondKey);
            double hits = count("apikey", "hit");
            auth.application(key);
            auth.application(secondKey);
            assertThat(count("apikey", "hit") - hits).isGreaterThanOrEqualTo(2);

            authorization.saveRole(roleId, new RoleInput(code, "跨应用岗位", "", false, Set.of(), permissions), ACTOR);
            double misses = count("apikey", "miss");
            assertThat(auth.application(key).applicationId()).isEqualTo(a1);
            assertThat(auth.application(secondKey).applicationId()).isEqualTo(secondApp);
            assertThat(count("apikey", "miss") - misses).isGreaterThanOrEqualTo(2);
        } finally {
            if (roleId != null) db.update("DELETE FROM global_roles WHERE id=?", roleId);
            db.update("DELETE FROM application_permissions WHERE application_id IN (?,?)", a1, secondApp);
            db.update("DELETE FROM applications WHERE id=?", secondApp);
        }
    }
}
