package com.melonhub.rbac.requirements.f_audit_guard;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.requirements.support.RbacIntegrationSupport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 对应需求：R21（见 doc/requirements.md）。 */
class R21_AuditScopeIntegrationTest extends RbacIntegrationSupport {

    @DisplayName("R21 全局授权审计与应用数据范围分开")
    @Test void auditDistinguishesGlobalChangesFromApplicationEvents() {
        String actor = external;
        r.audit(actor, "GLOBAL_ROLE_UPDATED", "全局角色", null, null);
        r.audit(actor, "PERMISSION_UPDATED", "应用", null, a1, "应用权限");
        assertThat(r.events(null, null, Visibility.ALL, actor, null, null, null, null, 1, 20).get("total")).isEqualTo(2L);
        Map<String, Object> page = r.events(null, null, new Visibility(List.of(a1), null), actor, null, null, null, null, 1, 20);
        assertThat(page.get("total")).isEqualTo(1L);
        assertThat(((List<Map<String, Object>>) page.get("items")).get(0).get("detail")).isEqualTo("应用权限");
    }
}
