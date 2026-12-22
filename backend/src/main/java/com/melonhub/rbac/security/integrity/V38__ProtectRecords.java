package com.melonhub.rbac.security.integrity;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

/** 仅由 Flyway 在 V37 后执行。分页只更新旧明文行，重复运行时先验证现有签名。 */
@Component
public class V38__ProtectRecords extends BaseJavaMigration {
    private final RecordProtection protection;
    private final ObjectMapper json = new ObjectMapper();
    public V38__ProtectRecords(RecordProtection protection) { this.protection = protection; }

    @Override
    public void migrate(Context context) throws Exception {
        run(context.getConnection(), true);
    }

    public void run(Connection db, boolean initial) throws Exception {
        for (String table : List.of("users", "global_role_grants", "global_roles", "rbac_constraints")) {
            long before = count(db, table);
            // V41 后的密钥轮换沿用原签名字段顺序，原部门占位恒为 null。
            String columns = "*";
            if (!initial && table.equals("users")) {
                try (Statement metadata = db.createStatement(); ResultSet shape = metadata.executeQuery("SELECT * FROM users WHERE 1=0")) {
                    for (int i = 1; i <= shape.getMetaData().getColumnCount(); i++) {
                        if ("security_version".equalsIgnoreCase(shape.getMetaData().getColumnName(i))) {
                            columns = "*,NULL AS active_department_id,security_version AS context_version";
                        }
                    }
                }
            }
            long last = -1;
            long seen = 0;
            while (true) {
                try (PreparedStatement select = db.prepareStatement(
                        "SELECT " + columns + " FROM " + table + " WHERE id > ? ORDER BY id LIMIT 250 FOR UPDATE")) {
                    select.setLong(1, last);
                    try (ResultSet rs = select.executeQuery()) {
                        if (!rs.next()) break;
                        do {
                            last = rs.getLong("id");
                            seen++;
                            switch (table) {
                                case "users" -> user(db, rs, last, initial);
                                case "global_role_grants" -> grant(db, rs, last, initial);
                                case "global_roles" -> permissions(db, last, initial);
                                case "rbac_constraints" -> constraint(db, rs, last, initial);
                                default -> throw new IllegalArgumentException();
                            }
                        } while (rs.next());
                    }
                }
            }
            if (seen != before || before != count(db, table)) throw new SQLException("回填计数不一致");
            org.slf4j.LoggerFactory.getLogger(getClass()).info("Integrity {} before={} after={}", table, before, seen);
        }
    }

    private long count(Connection db, String table) throws SQLException {
        try (Statement s = db.createStatement(); ResultSet rows = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private boolean change(String old, boolean initial, String type, long id, Object... fields) {
        if (initial && old == null) return true;
        protection.verify(old, type, id, fields);
        return !old.startsWith(protection.version() + ":");
    }

    private void user(Connection db, ResultSet row, long id, boolean initial) throws Exception {
        String name = row.getString("name"), phone = row.getString("telephone"), old = row.getString("signature");
        if (old != null) {
            name = protection.decrypt(name);
            phone = protection.decrypt(phone);
        }
        Object[] values = {name, row.getString("external_id"), row.getString("email"), row.getString("position"),
                phone, row.getBoolean("enabled"), row.getObject("active_department_id", Long.class),
                row.getLong("context_version"), row.getTimestamp("created_at").toInstant(), row.getString("name_index")};
        if (!change(old, initial, "users", id, values)) return;
        values[9] = protection.index(name);
        execute(db, "UPDATE users SET name=?,telephone=?,name_index=?,signature=? WHERE id=?",
                protection.encrypt(name), protection.encrypt(phone), values[9], protection.sign("users", id, values), id);
    }

    private void grant(Connection db, ResultSet row, long id, boolean initial) throws Exception {
        Timestamp expires = row.getTimestamp("expires_at");
        Object[] values = { row.getLong("user_id"), row.getLong("role_id"), row.getString("grant_id"),
                row.getString("granted_by"), expires == null ? null : expires.toInstant() };
        if (change(row.getString("signature"), initial, "grants", id, values)) {
            execute(db, "UPDATE global_role_grants SET signature=? WHERE id=?", protection.sign("grants", id, values), id);
        }
    }

    private void constraint(Connection db, ResultSet row, long id, boolean initial) throws Exception {
        Map<String, Object> params = json.readValue(row.getString("params"), new TypeReference<>() {});
        Object[] values = {row.getString("scope"), row.getString("type"), params, row.getBoolean("enabled")};
        if (change(row.getString("signature"), initial, "constraints", id, values)) {
            execute(db, "UPDATE rbac_constraints SET signature=? WHERE id=?", protection.sign("constraints", id, values), id);
        }
    }

    private void permissions(Connection db, long role, boolean initial) throws Exception {
        Set<Long> ids = new TreeSet<>();
        try (PreparedStatement links = db.prepareStatement(
                "SELECT permission_id,signature FROM global_role_permissions WHERE role_id=? FOR UPDATE")) {
            links.setLong(1, role);
            try (ResultSet rs = links.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong(1);
                    ids.add(id);
                    if (change(rs.getString(2), initial, "link", role, id)) {
                        execute(db, "UPDATE global_role_permissions SET signature=? WHERE role_id=? AND permission_id=?",
                                protection.sign("link", role, id), role, id);
                    }
                }
            }
        }
        try (PreparedStatement s = db.prepareStatement("SELECT signature FROM role_permission_seals WHERE role_id=? FOR UPDATE")) {
            s.setLong(1, role);
            try (ResultSet rs = s.executeQuery()) {
                String old = rs.next() ? rs.getString(1) : null;
                if (change(old, initial, "permissions", role, ids)) {
                    execute(db, "INSERT INTO role_permission_seals(signature,role_id) VALUES (?,?) ON DUPLICATE KEY UPDATE signature=VALUES(signature)",
                            protection.sign("permissions", role, ids), role);
                }
            }
        }
    }

    private void execute(Connection db, String sql, Object... args) throws SQLException {
        try (PreparedStatement update = db.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) update.setObject(i + 1, args[i]);
            update.executeUpdate();
        }
    }
}
