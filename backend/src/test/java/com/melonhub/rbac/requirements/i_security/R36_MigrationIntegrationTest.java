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
    private static final String FIRST_TEST_KEY = "01234567890123456789012345678901";
    private static final String SECOND_TEST_KEY = "23456789012345678901234567890123";
    private static final int ORIGINAL_VERSION = 1, ROTATED_VERSION = 2, NO_PREVIOUS_VERSION = 0;
    private static final int INVALID_CURRENT_VERSION = 0, INVALID_PREVIOUS_VERSION = -1;
    private static final List<VersionPair> INVALID_VERSIONS = List.of(
            new VersionPair(INVALID_CURRENT_VERSION, NO_PREVIOUS_VERSION),
            new VersionPair(ROTATED_VERSION, INVALID_PREVIOUS_VERSION),
            new VersionPair(ROTATED_VERSION, ROTATED_VERSION));
    private static final List<String> INVALID_ENVELOPES = List.of("plain", "other:1:f", "enc:1:x", "enc:no:x", "enc:2:!");
    private static final List<String> INVALID_SIGNATURES = List.of("1", "0:unknown", "x:bad", "2:bad");

    private static final int FIRST_ROW_ID = 1, MIGRATION_PAGE_SIZE = 250;
    private static final int FIRST_ROW_ON_SECOND_PAGE = MIGRATION_PAGE_SIZE + 1;
    private static final int GLOBAL_ROLE_COUNT = 2;
    private static final String USER_NAME_PREFIX = "测试", SECOND_PAGE_PHONE = "12345678901";
    private static final String USERS_TABLE = "users";
    private static final List<String> DOMAIN_RELATION_TABLES = List.of("user_roles", "role_permissions");
    private static final String ROTATED_CIPHER_PREFIX = "enc:" + ROTATED_VERSION + ":";
    private static final String ROTATED_SIGNATURE_FILTER = " WHERE signature LIKE '" + ROTATED_VERSION + ":%'";

    private static final String INSERT_USERS = """
            INSERT INTO users(id,name,telephone,enabled,created_at)
            WITH RECURSIVE n(i) AS (SELECT %s UNION ALL SELECT i+1 FROM n WHERE i<%s)
            SELECT i,CONCAT('%s',i),IF(i=%s,'%s',NULL),TRUE,NOW(6) FROM n
            """.formatted(FIRST_ROW_ID, FIRST_ROW_ON_SECOND_PAGE, USER_NAME_PREFIX, FIRST_ROW_ON_SECOND_PAGE, SECOND_PAGE_PHONE);
    private static final String INSERT_GLOBAL_ROLES = "INSERT INTO global_roles VALUES (1),(2)";
    private static final String INSERT_GLOBAL_GRANTS =
            "INSERT INTO global_role_grants VALUES (1,1,1,'a','b',NULL,NULL),(2,2,1,'c','d',NOW(),NULL)";
    private static final String INSERT_GLOBAL_PERMISSIONS = "INSERT INTO global_role_permissions VALUES (1,3,NULL),(1,4,NULL)";
    private static final String INSERT_CONSTRAINT =
            "INSERT INTO rbac_constraints VALUES (1,'USER_ROLE','CARDINALITY',JSON_OBJECT('maximum',3),true,NULL)";
    private static final String READ_SECOND_PAGE_NAME = "SELECT name FROM users WHERE id=" + FIRST_ROW_ON_SECOND_PAGE;
    private static final String READ_SECOND_PAGE_PHONE = "SELECT telephone FROM users WHERE id=" + FIRST_ROW_ON_SECOND_PAGE;
    private static final String REMOVE_SIGNED_PERMISSION = "DELETE FROM global_role_permissions WHERE permission_id=4";
    private static final String INSERT_DOMAIN_GRANT =
            "INSERT INTO user_roles VALUES(1,%s,3,4,NULL,'fixture',CURRENT_TIMESTAMP,'batch',NULL)";
    private static final String INSERT_DOMAIN_PERMISSION = "INSERT INTO role_permissions VALUES(2,%s,3,4,NULL)";
    private static final String SET_DOMAIN_GRANT_EXPIRY =
            "UPDATE user_roles SET expires_at=CURRENT_TIMESTAMP WHERE role_id=" + FIRST_ROW_ON_SECOND_PAGE;
    private static final String REMOVE_DOMAIN_PERMISSION_SIGNATURE =
            "UPDATE role_permissions SET signature=NULL WHERE permission_id=" + FIRST_ROW_ON_SECOND_PAGE;
    private static final String CLEAR_DOMAIN_GRANT_EXPIRY =
            "UPDATE user_roles SET expires_at=NULL WHERE role_id=" + FIRST_ROW_ON_SECOND_PAGE;

    private record VersionPair(int current, int previous) {}

    @Value("${spring.datasource.url}") private String url;
    @Value("${spring.datasource.username}") private String username;
    @Value("${spring.datasource.password}") private String password;

    private RecordProtection keys(int version, int old) {
        String key = version == ORIGINAL_VERSION ? FIRST_TEST_KEY : SECOND_TEST_KEY;
        return new RecordProtection(new FieldCipher(key), new RecordSigner(key), version, old, FIRST_TEST_KEY, FIRST_TEST_KEY);
    }

    @Test
    void rejectsInvalidVersionsAndMalformedEnvelopes() {
        for (VersionPair pair : INVALID_VERSIONS) {
            assertThatThrownBy(() -> keys(pair.current(), pair.previous())).isInstanceOf(IllegalArgumentException.class);
        }
        RecordProtection active = keys(ROTATED_VERSION, NO_PREVIOUS_VERSION);
        for (String text : INVALID_ENVELOPES) {
            assertThatThrownBy(() -> active.decrypt(text)).isInstanceOf(ApiException.class);
        }
        for (String text : INVALID_SIGNATURES) {
            assertThatThrownBy(() -> active.verify(text, USERS_TABLE, FIRST_ROW_ID)).isInstanceOf(ApiException.class);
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
