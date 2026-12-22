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

/** R36 独立用例。 */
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
            sql.execute("""
                    INSERT INTO users(id,name,telephone,enabled,created_at)
                    WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM n WHERE i<251)
                    SELECT i,CONCAT('测试',i),IF(i=251,'12345678901',NULL),TRUE,NOW(6) FROM n
                    """);
            sql.execute("INSERT INTO global_roles VALUES (1),(2)");
            sql.execute("INSERT INTO global_role_grants VALUES (1,1,1,'a','b',NULL,NULL),(2,2,1,'c','d',NOW(),NULL)");
            sql.execute("INSERT INTO global_role_permissions VALUES (1,3,NULL),(1,4,NULL)");
            sql.execute("INSERT INTO rbac_constraints VALUES (1,'USER_ROLE','CARDINALITY',JSON_OBJECT('maximum',3),true,NULL)");
            RecordProtection old = keys(1, 0);
            V38__ProtectRecords initial = new V38__ProtectRecords(old);
            initial.run(db, true);
            String before = value(sql, "SELECT name FROM users WHERE id=251");
            assertThat(old.decrypt(before)).isEqualTo("测试251");
            initial.run(db, true);
            assertThat(value(sql, "SELECT name FROM users WHERE id=251")).isEqualTo(before);
            RecordProtection active = keys(2, 1);
            V38__ProtectRecords rotate = new V38__ProtectRecords(active);
            rotate.run(db, false);
            new V38__ProtectRecords(keys(2, 0)).run(db, false);
            assertThat(value(sql, "SELECT COUNT(*) FROM users WHERE signature LIKE '2:%'")).isEqualTo("251");
            assertThat(value(sql, "SELECT COUNT(*) FROM role_permission_seals WHERE signature LIKE '2:%'")).isEqualTo("2");
            assertThat(active.decrypt(value(sql, "SELECT telephone FROM users WHERE id=251"))).isEqualTo("12345678901");
            assertThat(value(sql, "SELECT name FROM users WHERE id=251")).isNotEqualTo(before).startsWith("enc:2:");
            sql.execute("DELETE FROM global_role_permissions WHERE permission_id=4");
            assertThatThrownBy(() -> rotate.run(db, false)).isInstanceOf(ApiException.class);
            db.rollback();
        }
    }
}
