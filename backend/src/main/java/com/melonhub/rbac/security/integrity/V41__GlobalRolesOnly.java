package com.melonhub.rbac.security.integrity;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

/**
 * 旧关系即使已经过期也不能自动提升为全局权限。部署前须停止所有旧写入方。
 * MySQL 的 DDL 隐式提交，因此先完成所有检查，再按外键顺序删除空表。
 */
@Component
public final class V41__GlobalRolesOnly extends BaseJavaMigration {
    private static final List<String> RETIRED = List.of(
            "access_review_items", "access_requests", "access_reviews",
            "context_roles", "permission_contexts", "role_inheritances",
            "user_roles", "role_permissions", "roles", "permissions",
            "permission_merge_archive", "permission_migration_archive", "role_migration_archive");

    @Override public boolean canExecuteInTransaction() { return false; }

    @Override public void migrate(Context context) throws SQLException {
        apply(context.getConnection());
    }

    public void apply(Connection db) throws SQLException {
        try (Statement sql = db.createStatement()) {
            for (String table : RETIRED) {
                requireEmpty(sql, "SELECT 1 FROM " + table + " LIMIT 1", table);
            }
            requireEmpty(sql, "SELECT 1 FROM users WHERE active_department_id IS NOT NULL LIMIT 1", "users");
            requireEmpty(sql, """
                    SELECT 1 FROM rbac_constraints
                    WHERE COALESCE(JSON_UNQUOTE(JSON_EXTRACT(params, '$.kind')), 'GLOBAL') <> 'GLOBAL'
                       OR JSON_CONTAINS_PATH(params, 'one', '$.departmentId') LIMIT 1
                    """, "rbac_constraints");
            requireEmpty(sql, """
                    SELECT 1 FROM admin_functions WHERE code IN
                    ('authorization.view','authorization.configure','authorization.assign','authorization.import')
                    """, "admin_functions");
            requireEmpty(sql, """
                    SELECT 1 FROM application_permissions p JOIN applications a ON a.id=p.application_id
                    WHERE a.code='melonhub-console' AND p.code IN
                    ('authorization.view','authorization.configure','authorization.assign','authorization.import')
                    """, "application_permissions");
            String foreignKey;
            try (ResultSet row = sql.executeQuery("""
                    SELECT constraint_name FROM information_schema.key_column_usage
                    WHERE table_schema=DATABASE() AND table_name='users' AND column_name='active_department_id'
                      AND referenced_table_name='departments'
                    """)) {
                if (!row.next()) throw new SQLException("无法定位原用户部门外键");
                foreignKey = row.getString(1);
                if (!foreignKey.matches("[A-Za-z0-9_]+") || row.next()) throw new SQLException("用户部门外键不唯一");
            }
            // 保留权限主键和有签名的关联；只改内置控制台的功能编码。
            renameFunction(sql, "view", "view", "查看全局授权");
            renameFunction(sql, "configure", "configure", "配置全局角色与应用权限");
            renameFunction(sql, "assign", "assign", "分配全局角色");
            renameFunction(sql, "transfer", "import", "批量导入全局角色分配");
            sql.executeUpdate("UPDATE webhooks SET events=REPLACE(events,'user.contexts.revoked','user.sessions.revoked') "
                    + "WHERE FIND_IN_SET('user.contexts.revoked',events)>0");
            // V38 签名串的第七个值保留为 null。账号安全版本和全部旧签名保持原值。
            sql.execute("ALTER TABLE users DROP FOREIGN KEY " + foreignKey
                    + ", DROP COLUMN active_department_id, RENAME COLUMN context_version TO security_version");
            sql.execute("DROP TABLE " + String.join(", ", RETIRED));
        }
    }

    // 参数均为本迁移内的固定常量。
    private static void renameFunction(Statement sql, String previous, String replacement, String name) throws SQLException {
        String from = "'domain." + previous + "'";
        String to = "'authorization." + replacement + "'";
        sql.executeUpdate("INSERT INTO admin_functions(code,name,category,sort_order) SELECT " + to
                + ",'" + name + "','全局授权',sort_order FROM admin_functions WHERE code=" + from);
        sql.executeUpdate("UPDATE admin_role_functions SET function_code=" + to + " WHERE function_code=" + from);
        sql.executeUpdate("DELETE FROM admin_functions WHERE code=" + from);
        sql.executeUpdate("UPDATE application_permissions p JOIN applications a ON a.id=p.application_id "
                + "SET p.code=" + to + ",p.name='" + name + "' WHERE a.code='melonhub-console' AND p.code=" + from);
    }

    private static void requireEmpty(Statement sql, String query, String table) throws SQLException {
        try (ResultSet row = sql.executeQuery(query)) {
            if (row.next()) throw new SQLException("V41 中止，先审核并归档旧数据，禁止自动扩大权限。表 " + table);
        }
    }
}
