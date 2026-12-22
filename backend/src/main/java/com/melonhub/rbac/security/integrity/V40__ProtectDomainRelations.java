package com.melonhub.rbac.security.integrity;

import java.sql.*;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

/** 隔离域复合主键按顺序分批锁定。只允许首次迁移补空签名，换钥前必须校验旧签名。 */
@Component
@lombok.RequiredArgsConstructor
public class V40__ProtectDomainRelations extends BaseJavaMigration {
    private final RecordProtection protection;

    @Override
    public void migrate(Context context) throws SQLException {
        run(context.getConnection(), true);
    }

    public void run(Connection db, boolean initial) throws SQLException {
        protect(db, initial, true);
        protect(db, initial, false);
    }

    private void protect(Connection db, boolean initial, boolean grants) throws SQLException {
        String table = grants ? "user_roles" : "role_permissions";
        String first = grants ? "user_id" : "role_id";
        String second = grants ? "role_id" : "permission_id";
        String kind = grants ? "domain-grant" : "domain-permission";
        String columns = "(" + first + "," + second + ")";
        long before = count(db, table);
        long seen = 0;
        long left = Long.MIN_VALUE;
        long right = Long.MIN_VALUE;
        try (PreparedStatement page = db.prepareStatement("SELECT * FROM " + table + " WHERE " + columns
                     + " > (?,?) ORDER BY " + first + "," + second + " LIMIT 250 FOR UPDATE");
             PreparedStatement update = db.prepareStatement("UPDATE " + table + " SET signature=? WHERE " + columns + "=(?,?)")) {
            while (seen < before) {
                page.setLong(1, left);
                page.setLong(2, right);
                try (ResultSet row = page.executeQuery()) {
                    if (!row.next()) throw new SQLException("关联记录计数不一致");
                    do {
                        left = row.getLong(first);
                        right = row.getLong(second);
                        seen++;
                        long department = row.getLong("department_id");
                        long application = row.getLong("application_id");
                        Timestamp expiry = grants ? row.getTimestamp("expires_at") : null;
                        Object[] values = grants
                                ? new Object[] { right, department, application, expiry == null ? null : expiry.toInstant(),
                                        row.getString("granted_by"), row.getTimestamp("granted_at").toInstant(), row.getString("grant_id") }
                                : new Object[] { right, department, application };
                        String old = row.getString("signature");
                        if (old != null || !initial) protection.verify(old, kind, left, values);
                        String signature = protection.sign(kind, left, values);
                        if (!signature.equals(old)) {
                            update.setString(1, signature);
                            update.setLong(2, left);
                            update.setLong(3, right);
                            if (update.executeUpdate() != 1) throw new SQLException("关联签名写入失败");
                        }
                    } while (row.next());
                }
            }
        }
        if (seen != before || before != count(db, table)) throw new SQLException("关联记录计数不一致");
        org.slf4j.LoggerFactory.getLogger(getClass()).info("Integrity {} before={} after={}", table, before, seen);
    }

    private long count(Connection db, String table) throws SQLException {
        try (Statement stmt = db.createStatement(); ResultSet rows = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
