package com.melonhub.rbac.requirements.i_security;

import com.melonhub.rbac.requirements.support.RbacIntegrationSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 从 HTTP 边界验证隔离域的两种旧关系。改库模拟存储损坏，清除一级缓存后读取。 */
class R36_DomainSignatureHttpIntegrationTest extends RbacIntegrationSupport {
    @Autowired EntityManager entities;

    @Test
    void rejectsChangedDepartmentGrant() throws Exception {
        String path = "/api/v1/departments/" + d1 + "/users/" + u1 + "/roles";
        mvc.perform(get(path).header("X-API-Key", key1)).andExpect(status().isOk());
        entities.flush();
        assertThat(db.update("UPDATE user_roles SET granted_by='changed' WHERE user_id=? AND role_id=?", u1, r1)).isOne();
        entities.clear();
        mvc.perform(get(path).header("X-API-Key", key1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }

    @Test
    void rejectsSubstitutedDepartmentPermission() throws Exception {
        String path = "/api/v1/departments/" + d1 + "/roles";
        mvc.perform(get(path).header("X-API-Key", key1)).andExpect(status().isOk());
        entities.flush();
        assertThat(db.update("UPDATE role_permissions SET permission_id=? WHERE role_id=? AND permission_id=?", p2, r1, p1)).isOne();
        entities.clear();
        mvc.perform(get(path).header("X-API-Key", key1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }
}
