package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.integrity.V40__ProtectDomainRelations;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

class R36_DomainMigrationRotatesCompositeKeysAndRejectsMissingOrChangedSignaturesIntegrationTest extends R36_MigrationIntegrationFixture {
    @Test
    void domainMigrationRotatesCompositeKeysAndRejectsMissingOrChangedSignatures() throws Exception {
        try (Connection db = DriverManager.getConnection(url, username, password);
                Statement sql = db.createStatement()) {
            db.setAutoCommit(false);
            sql.execute("""
                    CREATE TEMPORARY TABLE user_roles (
                    user_id BIGINT, role_id BIGINT, department_id BIGINT, application_id BIGINT,
                    expires_at TIMESTAMP NULL, granted_by TEXT, granted_at TIMESTAMP, grant_id TEXT,
                    signature VARCHAR(128), PRIMARY KEY(user_id,role_id))
                    """);
            sql.execute("""
                    CREATE TEMPORARY TABLE role_permissions (
                    role_id BIGINT, permission_id BIGINT, department_id BIGINT, application_id BIGINT,
                    signature VARCHAR(128), PRIMARY KEY(role_id,permission_id))
                    """);
            for (long id = FIRST_ROW_ID; id <= FIRST_ROW_ON_SECOND_PAGE; id++) {
                sql.addBatch(INSERT_DOMAIN_GRANT.formatted(id));
                sql.addBatch(INSERT_DOMAIN_PERMISSION.formatted(id));
            }
            sql.executeBatch();
            sql.execute(SET_DOMAIN_GRANT_EXPIRY);
            V40__ProtectDomainRelations initial = new V40__ProtectDomainRelations(keys(ORIGINAL_VERSION, NO_PREVIOUS_VERSION));
            initial.run(db, true);
            initial.run(db, true);
            new V40__ProtectDomainRelations(keys(ROTATED_VERSION, ORIGINAL_VERSION)).run(db, false);
            V40__ProtectDomainRelations current = new V40__ProtectDomainRelations(keys(ROTATED_VERSION, NO_PREVIOUS_VERSION));
            current.run(db, false);
            for (String table : DOMAIN_RELATION_TABLES) {
                try (ResultSet totals = sql.executeQuery("SELECT COUNT(*) FROM " + table + ROTATED_SIGNATURE_FILTER)) {
                    assertThat(totals.next()).isTrue();
                    assertThat(totals.getInt(1)).isEqualTo(FIRST_ROW_ON_SECOND_PAGE);
                }
            }
            sql.execute(REMOVE_DOMAIN_PERMISSION_SIGNATURE);
            assertThatThrownBy(() -> current.run(db, false)).isInstanceOf(ApiException.class);
            sql.execute(CLEAR_DOMAIN_GRANT_EXPIRY);
            assertThatThrownBy(() -> current.run(db, true)).isInstanceOf(ApiException.class);
            db.rollback();
        }
    }
}
