package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

class NoDepartmentAuthorizationStorageOrRoutesRemainIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void noDepartmentAuthorizationStorageOrRoutesRemain() throws Exception {
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()
                AND table_name IN ('roles','permissions','role_inheritances','permission_contexts','context_roles',
                'user_roles','role_permissions','access_requests','access_reviews','access_review_items',
                'permission_merge_archive','permission_migration_archive','role_migration_archive')
                """, Integer.class)).isZero();
        assertThat(db.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
                AND table_name='users' AND column_name IN ('active_department_id','context_version')
                """, Integer.class)).isZero();
        for (String path : OBSOLETE_ADMIN_ROUTES) {
            send(get(ADMIN + path), null).andExpect(status().isNotFound());
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_functions WHERE code LIKE 'domain.%'", Integer.class)).isZero();
    }
}
