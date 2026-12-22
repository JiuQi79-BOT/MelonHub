package com.melonhub.rbac.requirements.nfr_reliability;

import java.util.Map;

import static org.assertj.core.api.Assertions.*;

import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.Requests;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R14_R28_UpdatingGlobalRoleInvalidatesBothApplicationGenerationsIntegrationTest extends R14_R28_PermissionCacheIntegrationFixture {
    @DisplayName("R28 修改全局角色使所有受影响应用进入新缓存代")
    @Test void updatingGlobalRoleInvalidatesBothApplicationGenerations() {
        Map<String, Object> second = r.application(new Requests.Application(SECOND_APP_NAME, SECOND_APP_PREFIX + external, ""), ACTOR);
        long secondApp = ((Number) second.get("id")).longValue();
        String secondKey = (String) second.get("apiKey");
        Long roleId = null;
        try {
            long firstPermission = authorization.savePermission(a1, null, LOGIN_PERMISSION, ACTOR).id();
            long secondPermission = authorization.savePermission(secondApp, null, LOGIN_PERMISSION, ACTOR).id();
            String code = KEY_GENERATION_ROLE_PREFIX + external;
            Set<Long> permissions = Set.of(firstPermission, secondPermission);
            roleId = authorization.saveRole(null, new RoleInput(code, KEY_GENERATION_ROLE_NAME, "", true, Set.of(), permissions), ACTOR).id();

            auth.application(key);
            auth.application(secondKey);
            // 首次读写入密钥索引，第二次读才填充密钥判定缓存。
            auth.application(key);
            auth.application(secondKey);
            double hits = count(APPLICATION_KEY, CACHE_HIT);
            auth.application(key);
            auth.application(secondKey);
            assertThat(count(APPLICATION_KEY, CACHE_HIT) - hits).isGreaterThanOrEqualTo(APP_COUNT);

            authorization.saveRole(roleId, new RoleInput(code, KEY_GENERATION_ROLE_NAME, "", false, Set.of(), permissions), ACTOR);
            double misses = count(APPLICATION_KEY, CACHE_MISS);
            assertThat(auth.application(key).applicationId()).isEqualTo(a1);
            assertThat(auth.application(secondKey).applicationId()).isEqualTo(secondApp);
            assertThat(count(APPLICATION_KEY, CACHE_MISS) - misses).isGreaterThanOrEqualTo(APP_COUNT);
        } finally {
            if (roleId != null) db.update("DELETE FROM global_roles WHERE id=?", roleId);
            db.update("DELETE FROM application_permissions WHERE application_id IN (?,?)", a1, secondApp);
            db.update("DELETE FROM applications WHERE id=?", secondApp);
        }
    }
}
