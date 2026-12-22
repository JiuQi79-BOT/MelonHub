package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.integrity.V40__ProtectDomainRelations;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R36 独立用例。 */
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
            for (long id = 1; id <= 251; id++) {
                sql.addBatch("INSERT INTO user_roles VALUES(1," + id + ",3,4,NULL,'fixture',CURRENT_TIMESTAMP,'batch',NULL)");
                sql.addBatch("INSERT INTO role_permissions VALUES(2," + id + ",3,4,NULL)");
            }
            sql.executeBatch();
            sql.execute("UPDATE user_roles SET expires_at=CURRENT_TIMESTAMP WHERE role_id=251");
            V40__ProtectDomainRelations initial = new V40__ProtectDomainRelations(keys(1, 0));
            initial.run(db, true);
            initial.run(db, true);
            new V40__ProtectDomainRelations(keys(2, 1)).run(db, false);
            V40__ProtectDomainRelations current = new V40__ProtectDomainRelations(keys(2, 0));
            current.run(db, false);
            for (String table : List.of("user_roles", "role_permissions")) {
                try (ResultSet totals = sql.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE signature LIKE '2:%'")) {
                    assertThat(totals.next()).isTrue();
                    assertThat(totals.getInt(1)).isEqualTo(251);
                }
            }
            sql.execute("UPDATE role_permissions SET signature=NULL WHERE permission_id=251");
            assertThatThrownBy(() -> current.run(db, false)).isInstanceOf(ApiException.class);
            sql.execute("UPDATE user_roles SET expires_at=NULL WHERE role_id=251");
            assertThatThrownBy(() -> current.run(db, true)).isInstanceOf(ApiException.class);
            db.rollback();
        }
    }
}
