package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.integrity.RecordProtection;
import com.melonhub.rbac.security.integrity.V38__ProtectRecords;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

class R36_SecondPageRotationPreservesValuesAndRefusesToResignTamperingIntegrationTest extends R36_MigrationIntegrationFixture {
    @Test
    void secondPageRotationPreservesValuesAndRefusesToResignTampering() throws Exception {
        try (Connection db = DriverManager.getConnection(url, username, password);
                Statement sql = db.createStatement()) {
            db.setAutoCommit(false);
            sql.execute("""
                    CREATE TEMPORARY TABLE users (id BIGINT PRIMARY KEY, name TEXT, telephone TEXT, external_id TEXT,
                    email TEXT, position TEXT, enabled BOOLEAN, active_department_id BIGINT, context_version BIGINT,
                    created_at TIMESTAMP(6), name_index TEXT, signature TEXT)
                    """);
            sql.execute("CREATE TEMPORARY TABLE global_roles (id BIGINT PRIMARY KEY)");
            sql.execute("CREATE TEMPORARY TABLE global_role_grants (id BIGINT PRIMARY KEY, user_id BIGINT, role_id BIGINT,"
                    + " grant_id TEXT, granted_by TEXT, expires_at TIMESTAMP NULL, signature TEXT)");
            sql.execute("CREATE TEMPORARY TABLE global_role_permissions (role_id BIGINT, permission_id BIGINT, signature TEXT)");
            sql.execute("CREATE TEMPORARY TABLE role_permission_seals (role_id BIGINT PRIMARY KEY, signature TEXT)");
            sql.execute("CREATE TEMPORARY TABLE rbac_constraints (id BIGINT PRIMARY KEY, scope TEXT, type TEXT,"
                    + " params JSON, enabled BOOLEAN, signature TEXT)");
            sql.execute(INSERT_USERS);
            sql.execute(INSERT_GLOBAL_ROLES);
            sql.execute(INSERT_GLOBAL_GRANTS);
            sql.execute(INSERT_GLOBAL_PERMISSIONS);
            sql.execute(INSERT_CONSTRAINT);
            RecordProtection old = keys(ORIGINAL_VERSION, NO_PREVIOUS_VERSION);
            V38__ProtectRecords initial = new V38__ProtectRecords(old);
            initial.run(db, true);
            String before = value(sql, READ_SECOND_PAGE_NAME);
            assertThat(old.decrypt(before)).isEqualTo(USER_NAME_PREFIX + FIRST_ROW_ON_SECOND_PAGE);
            initial.run(db, true);
            assertThat(value(sql, READ_SECOND_PAGE_NAME)).isEqualTo(before);
            RecordProtection active = keys(ROTATED_VERSION, ORIGINAL_VERSION);
            V38__ProtectRecords rotate = new V38__ProtectRecords(active);
            rotate.run(db, false);
            new V38__ProtectRecords(keys(ROTATED_VERSION, NO_PREVIOUS_VERSION)).run(db, false);
            assertThat(value(sql, "SELECT COUNT(*) FROM users" + ROTATED_SIGNATURE_FILTER))
                    .isEqualTo(String.valueOf(FIRST_ROW_ON_SECOND_PAGE));
            assertThat(value(sql, "SELECT COUNT(*) FROM role_permission_seals" + ROTATED_SIGNATURE_FILTER))
                    .isEqualTo(String.valueOf(GLOBAL_ROLE_COUNT));
            assertThat(active.decrypt(value(sql, READ_SECOND_PAGE_PHONE))).isEqualTo(SECOND_PAGE_PHONE);
            assertThat(value(sql, READ_SECOND_PAGE_NAME)).isNotEqualTo(before).startsWith(ROTATED_CIPHER_PREFIX);
            sql.execute(REMOVE_SIGNED_PERMISSION);
            assertThatThrownBy(() -> rotate.run(db, false)).isInstanceOf(ApiException.class);
            db.rollback();
        }
    }
}
