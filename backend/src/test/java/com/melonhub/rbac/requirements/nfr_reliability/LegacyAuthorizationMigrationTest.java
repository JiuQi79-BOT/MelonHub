package com.melonhub.rbac.requirements.nfr_reliability;

import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import com.melonhub.infrastructure.security.crypto.FieldCipher;
import com.melonhub.infrastructure.security.integrity.RecordSigner;
import com.melonhub.rbac.security.integrity.RecordProtection;
import com.melonhub.rbac.security.integrity.V38__ProtectRecords;
import com.melonhub.rbac.security.integrity.V40__ProtectDomainRelations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 在空的专用本机库载入 V17 数据，再逐行比较升级后的旧授权和治理历史。 */
@EnabledIfSystemProperty(named = "melonhub.legacy-migration.rehearsal", matches = "true")
class LegacyAuthorizationMigrationTest {
    @Test
    @DisplayName("V21 V17 角色、继承、授予期和治理历史在新结构升级后可完整回读")
    void appliesMigrationsToASeededV17SchemaWithoutChangingLegacyDecisions() throws Exception {
        String jdbc = System.getenv("TEST_DB_URL");
        String port = System.getenv("LOCAL_DB_PORT");
        CloudTestDatabaseGuard.validate(jdbc, "127.0.0.1", port);
        assertThat(Integer.parseInt(port)).isGreaterThanOrEqualTo(1024).isNotEqualTo(3306);
        DriverManagerDataSource source = new DriverManagerDataSource(jdbc, System.getenv("TEST_DB_USERNAME"), System.getenv("TEST_DB_PASSWORD"));
        JdbcTemplate db = new JdbcTemplate(source);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()", Long.class))
                .as("A fresh dedicated local MySQL instance is required").isZero();

        Flyway.configure().dataSource(source).target("17").load().migrate();
        db.update("INSERT INTO departments(id, name, code) VALUES (1, 'Migration department', 'migration-dept')");
        db.update("INSERT INTO applications(id, name, code) VALUES (1, 'Migration application', 'migration-app')");
        db.update("INSERT INTO users(id, name, external_id) VALUES (1, 'Migration user', 'migration-user')");
        db.update("INSERT INTO memberships(user_id, department_id) VALUES (1, 1)");
        db.update("""
                INSERT INTO roles(id, department_id, application_id, name, code) VALUES
                    (1, 1, 1, 'Base role', 'base'), (2, 1, 1, 'Inherited role', 'child')
                """);
        db.update("INSERT INTO role_inheritances(child_role_id, parent_role_id, department_id, application_id) VALUES (2,1,1,1)");
        db.update("""
                INSERT INTO permissions(id, department_id, application_id, name, code, resource, action)
                    VALUES (1,1,1,'Read','fixture:read','fixture','read')
                """);
        db.update("INSERT INTO role_permissions(role_id, permission_id, department_id, application_id) VALUES (1,1,1,1)");
        db.update("""
                INSERT INTO user_roles(user_id, role_id, department_id, application_id, expires_at, granted_by, grant_id) VALUES
                    (1,1,1,1,'2020-01-01 00:00:00','fixture','00000000-0000-0000-0000-000000000001'),
                    (1,2,1,1,'2035-01-01 00:00:00','fixture','00000000-0000-0000-0000-000000000002')
                """);
        db.update("""
                INSERT INTO access_requests(user_id, department_id, application_id, role_id, status,
                    reason, requested_by, user_name, external_id, role_code, role_name, department_name)
                VALUES (1,1,1,2,'APPROVED','fixture','fixture','Migration user','migration-user','child','Inherited role','Migration department')
                """);
        db.update("""
                INSERT INTO access_reviews(id, name, application_id, department_id, status, created_by)
                VALUES (1,'Migration review',1,1,'CLOSED','fixture')
                """);
        db.update("""
                INSERT INTO access_review_items(review_id, user_id, role_id, department_id, decision, applied, grant_id)
                VALUES (1,1,2,1,'KEEP',TRUE,'00000000-0000-0000-0000-000000000002')
                """);
        db.update("INSERT INTO admin_accounts(username, password_hash) VALUES ('migration-admin','fixture-disabled')");
        List<List<Map<String, Object>>> before = snapshot(db);
        Path backup = backupLegacyDatabase(port);

        RecordProtection protection = new RecordProtection(
                new FieldCipher(java.util.UUID.randomUUID().toString().replace("-", "")),
                new RecordSigner(java.util.UUID.randomUUID().toString().replace("-", "")), 1, 0, "", "");
        // 本例保留非空旧授权，先验证 V40 保护与备份，再单独验证 V41 的拒绝路径。
        // 不能让新加入的 SQL 迁移越过未在此注册的 V41 Java 迁移。
        Flyway flyway = Flyway.configure().dataSource(source).target("40")
                .javaMigrations(new V38__ProtectRecords(protection), new V40__ProtectDomainRelations(protection)).load();
        flyway.migrate();
        flyway.validate();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("40");
        String encrypted = db.queryForObject("SELECT name FROM users WHERE id=1", String.class);
        assertThat(encrypted).startsWith("enc:1:");
        assertThat(protection.decrypt(encrypted)).isEqualTo("Migration user");
        assertThat(db.queryForObject("SELECT signature FROM users WHERE id=1", String.class)).startsWith("1:");
        assertThat(snapshot(db)).isEqualTo(before);
        try (java.sql.Connection connection = source.getConnection()) {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> new com.melonhub.rbac.security.integrity.V41__GlobalRolesOnly().apply(connection))
                    .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("V41");
        }
        assertThat(snapshot(db)).isEqualTo(before);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM users WHERE active_department_id IS NULL", Long.class)).isNotNull();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM global_role_grants WHERE user_id=1", Long.class)).isZero();
        if (backup != null) restoreLegacyDatabase(backup, port, before);
    }

    private static Path backupLegacyDatabase(String fromPort) throws Exception {
        if (System.getenv("MELONHUB_RESTORE_TEST_PORT") == null) return null;
        Path backup = Files.createTempFile(Path.of("..", ".local", "preflight"), "legacy-v17-", ".sql");
        ProcessBuilder dump = mysqlTool("mysqldump", fromPort, "--single-transaction", "--no-tablespaces",
                "--set-gtid-purged=OFF", "melonhub_rbac_test");
        run(dump.redirectOutput(backup.toFile()));
        return backup;
    }

    private static void restoreLegacyDatabase(Path backup, String fromPort, List<List<Map<String, Object>>> before) throws Exception {
        String restorePort = System.getenv("MELONHUB_RESTORE_TEST_PORT");
        assertThat(Integer.parseInt(restorePort)).isGreaterThanOrEqualTo(1024).isNotEqualTo(3306);
        assertThat(restorePort).isNotEqualTo(fromPort);
        String url = "jdbc:mysql://127.0.0.1:" + restorePort + "/melonhub_rbac_test?serverTimezone=Asia/Shanghai&sslMode=REQUIRED";
        DriverManagerDataSource source = new DriverManagerDataSource(url, System.getenv("TEST_DB_USERNAME"), System.getenv("TEST_DB_PASSWORD"));
        JdbcTemplate restored = new JdbcTemplate(source);
        assertThat(restored.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()", Long.class)).isZero();
        run(mysqlTool("mysql", restorePort, "melonhub_rbac_test").redirectInput(backup.toFile()));
        Flyway flyway17 = Flyway.configure().dataSource(source).target("17").load();
        assertThat(flyway17.info().current().getVersion().getVersion()).isEqualTo("17");
        assertThat(snapshot(restored)).isEqualTo(before);
    }

    private static ProcessBuilder mysqlTool(String tool, String port, String... arguments) {
        String bin = System.getenv("MELONHUB_RESTORE_TEST_MYSQL_BIN");
        String program = System.getProperty("os.name").startsWith("Windows") ? tool + ".exe" : tool;
        ArrayList<String> command = new java.util.ArrayList<>(List.of(Path.of(bin, program).toString(), "--no-defaults",
                "--host=127.0.0.1", "--port=" + port, "--ssl-mode=REQUIRED", "--user=" + System.getenv("TEST_DB_USERNAME")));
        command.addAll(List.of(arguments));
        ProcessBuilder process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
        process.environment().put("MYSQL_PWD", System.getenv("TEST_DB_PASSWORD"));
        return process;
    }

    private static void run(ProcessBuilder command) throws Exception {
        Process child = command.start();
        try {
            assertThat(child.waitFor(30, TimeUnit.SECONDS)).as("Local MySQL backup/restore finished").isTrue();
            assertThat(child.exitValue()).as("Local MySQL backup/restore succeeded").isZero();
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }

    private static List<List<Map<String, Object>>> snapshot(JdbcTemplate db) {
        return List.of(
                db.queryForList("SELECT id, department_id, application_id, code, enabled FROM roles ORDER BY id"),
                db.queryForList("SELECT * FROM role_inheritances ORDER BY child_role_id, parent_role_id"),
                db.queryForList("""
                        SELECT user_id, role_id, department_id, application_id, expires_at, granted_by, granted_at, grant_id
                        FROM user_roles ORDER BY user_id, role_id
                        """),
                db.queryForList("""
                        WITH RECURSIVE effective_roles(id) AS (
                            SELECT ur.role_id FROM user_roles ur JOIN roles r ON r.id=ur.role_id AND r.enabled
                            WHERE ur.user_id=1 AND (ur.expires_at IS NULL OR ur.expires_at > CURRENT_TIMESTAMP)
                            UNION DISTINCT
                            SELECT h.parent_role_id FROM effective_roles e
                            JOIN role_inheritances h ON h.child_role_id=e.id
                            JOIN roles r ON r.id=h.parent_role_id AND r.enabled
                        )
                        SELECT DISTINCT p.code FROM effective_roles e
                        JOIN role_permissions rp ON rp.role_id=e.id
                        JOIN permissions p ON p.id=rp.permission_id
                        ORDER BY p.code
                        """),
                db.queryForList("SELECT id, status, role_code, role_name, user_name, external_id FROM access_requests ORDER BY id"),
                db.queryForList("""
                        SELECT i.id, i.review_id, v.status, i.decision, i.applied, i.grant_id
                        FROM access_review_items i JOIN access_reviews v ON v.id=i.review_id ORDER BY i.id
                        """),
                db.queryForList("SELECT id, enabled, role, credential_version FROM admin_accounts ORDER BY id"));
    }
}
