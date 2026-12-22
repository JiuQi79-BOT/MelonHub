package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import com.melonhub.rbac.requirements.support.RbacIntegrationSupport;
import com.melonhub.rbac.security.integrity.RecordProtection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;

/** 用独立物理连接的临时表覆盖 V38、V40 分页、重跑及换钥。关闭连接自动丢弃临时数据。 */
abstract class R36_MigrationIntegrationFixture extends RbacIntegrationSupport {
    protected static final String FIRST_TEST_KEY = "01234567890123456789012345678901";
    protected static final String SECOND_TEST_KEY = "23456789012345678901234567890123";
    protected static final int ORIGINAL_VERSION = 1, ROTATED_VERSION = 2, NO_PREVIOUS_VERSION = 0;
    protected static final int INVALID_CURRENT_VERSION = 0, INVALID_PREVIOUS_VERSION = -1;
    protected static final List<VersionPair> INVALID_VERSIONS = List.of(
            new VersionPair(INVALID_CURRENT_VERSION, NO_PREVIOUS_VERSION),
            new VersionPair(ROTATED_VERSION, INVALID_PREVIOUS_VERSION),
            new VersionPair(ROTATED_VERSION, ROTATED_VERSION));
    protected static final List<String> INVALID_ENVELOPES = List.of("plain", "other:1:f", "enc:1:x", "enc:no:x", "enc:2:!");
    protected static final List<String> INVALID_SIGNATURES = List.of("1", "0:unknown", "x:bad", "2:bad");

    protected static final int FIRST_ROW_ID = 1, MIGRATION_PAGE_SIZE = 250;
    protected static final int FIRST_ROW_ON_SECOND_PAGE = MIGRATION_PAGE_SIZE + 1;
    protected static final int GLOBAL_ROLE_COUNT = 2;
    protected static final String USER_NAME_PREFIX = "测试", SECOND_PAGE_PHONE = "12345678901";
    protected static final String USERS_TABLE = "users";
    protected static final List<String> DOMAIN_RELATION_TABLES = List.of("user_roles", "role_permissions");
    protected static final String ROTATED_CIPHER_PREFIX = "enc:" + ROTATED_VERSION + ":";
    protected static final String ROTATED_SIGNATURE_FILTER = " WHERE signature LIKE '" + ROTATED_VERSION + ":%'";

    protected static final String INSERT_USERS = """
            INSERT INTO users(id,name,telephone,enabled,created_at)
            WITH RECURSIVE n(i) AS (SELECT %s UNION ALL SELECT i+1 FROM n WHERE i<%s)
            SELECT i,CONCAT('%s',i),IF(i=%s,'%s',NULL),TRUE,NOW(6) FROM n
            """.formatted(FIRST_ROW_ID, FIRST_ROW_ON_SECOND_PAGE, USER_NAME_PREFIX, FIRST_ROW_ON_SECOND_PAGE, SECOND_PAGE_PHONE);
    protected static final String INSERT_GLOBAL_ROLES = "INSERT INTO global_roles VALUES (1),(2)";
    protected static final String INSERT_GLOBAL_GRANTS =
            "INSERT INTO global_role_grants VALUES (1,1,1,'a','b',NULL,NULL),(2,2,1,'c','d',NOW(),NULL)";
    protected static final String INSERT_GLOBAL_PERMISSIONS = "INSERT INTO global_role_permissions VALUES (1,3,NULL),(1,4,NULL)";
    protected static final String INSERT_CONSTRAINT =
            "INSERT INTO rbac_constraints VALUES (1,'USER_ROLE','CARDINALITY',JSON_OBJECT('maximum',3),true,NULL)";
    protected static final String READ_SECOND_PAGE_NAME = "SELECT name FROM users WHERE id=" + FIRST_ROW_ON_SECOND_PAGE;
    protected static final String READ_SECOND_PAGE_PHONE = "SELECT telephone FROM users WHERE id=" + FIRST_ROW_ON_SECOND_PAGE;
    protected static final String REMOVE_SIGNED_PERMISSION = "DELETE FROM global_role_permissions WHERE permission_id=4";
    protected static final String INSERT_DOMAIN_GRANT =
            "INSERT INTO user_roles VALUES(1,%s,3,4,NULL,'fixture',CURRENT_TIMESTAMP,'batch',NULL)";
    protected static final String INSERT_DOMAIN_PERMISSION = "INSERT INTO role_permissions VALUES(2,%s,3,4,NULL)";
    protected static final String SET_DOMAIN_GRANT_EXPIRY =
            "UPDATE user_roles SET expires_at=CURRENT_TIMESTAMP WHERE role_id=" + FIRST_ROW_ON_SECOND_PAGE;
    protected static final String REMOVE_DOMAIN_PERMISSION_SIGNATURE =
            "UPDATE role_permissions SET signature=NULL WHERE permission_id=" + FIRST_ROW_ON_SECOND_PAGE;
    protected static final String CLEAR_DOMAIN_GRANT_EXPIRY =
            "UPDATE user_roles SET expires_at=NULL WHERE role_id=" + FIRST_ROW_ON_SECOND_PAGE;

    protected record VersionPair(int current, int previous) {}

    @Value("${spring.datasource.url}") protected String url;
    @Value("${spring.datasource.username}") protected String username;
    @Value("${spring.datasource.password}") protected String password;

    protected RecordProtection keys(int version, int old) {
        String key = version == ORIGINAL_VERSION ? FIRST_TEST_KEY : SECOND_TEST_KEY;
        return new RecordProtection(new FieldCipher(key), new RecordSigner(key), version, old, FIRST_TEST_KEY, FIRST_TEST_KEY);
    }

    protected String value(Statement sql, String query) throws Exception {
        try (ResultSet rows = sql.executeQuery(query)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }

}
