package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.requirements.support.RbacIntegrationSupport;
import com.melonhub.rbac.security.integrity.RecordProtection;
import com.melonhub.rbac.security.integrity.V38__ProtectRecords;
import com.melonhub.rbac.security.integrity.V40__ProtectDomainRelations;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

/** 用独立物理连接的临时表覆盖 V38、V40 分页、重跑及换钥。关闭连接自动丢弃临时数据。 */
class R36_MigrationIntegrationTest extends RbacIntegrationSupport {
    private static final String FIRST = "01234567890123456789012345678901";
    private static final String SECOND = "23456789012345678901234567890123";
    @Value("${spring.datasource.url}") private String url;
    @Value("${spring.datasource.username}") private String username;
    @Value("${spring.datasource.password}") private String password;

    private RecordProtection keys(int version, int old) {
        String key = version == 1 ? FIRST : SECOND;
        return new RecordProtection(new FieldCipher(key), new RecordSigner(key), version, old, FIRST, FIRST);
    }

    @Test
    void rejectsInvalidVersionsAndMalformedEnvelopes() {
        assertThatThrownBy(() -> keys(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> keys(2, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> keys(2, 2)).isInstanceOf(IllegalArgumentException.class);
        RecordProtection active = keys(2, 0);
        for (String text : List.of("plain", "other:1:f", "enc:1:x", "enc:no:x", "enc:2:!")) {
            assertThatThrownBy(() -> active.decrypt(text)).isInstanceOf(ApiException.class);
        }
        for (String text : List.of("1", "0:unknown", "x:bad", "2:bad")) {
            assertThatThrownBy(() -> active.verify(text, "users", 1)).isInstanceOf(ApiException.class);
        }
    }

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

    private String value(Statement sql, String query) throws Exception {
        try (ResultSet rows = sql.executeQuery(query)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }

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
