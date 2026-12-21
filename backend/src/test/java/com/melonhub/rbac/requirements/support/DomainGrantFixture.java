package com.melonhub.rbac.requirements.support;

import com.melonhub.rbac.security.integrity.RecordProtection;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;

/** 为直接用测试时钟构造的过期场景和并发事务生成合法签名。篡改用例不调用本方法。 */
public final class DomainGrantFixture {
    private DomainGrantFixture() {}

    public static void sign(JdbcTemplate db, RecordProtection protection, long user, long role) {
        String signature = db.queryForObject("SELECT * FROM user_roles WHERE user_id=? AND role_id=?", (row, index) -> {
            Timestamp expiry = row.getTimestamp("expires_at");
            return protection.sign("domain-grant", user, role, row.getLong("department_id"), row.getLong("application_id"),
                    expiry == null ? null : expiry.toInstant(), row.getString("granted_by"),
                    row.getTimestamp("granted_at").toInstant(), row.getString("grant_id"));
        }, user, role);
        if (db.update("UPDATE user_roles SET signature=? WHERE user_id=? AND role_id=?", signature, user, role) != 1) {
            throw new IllegalStateException("隔离域测试授权缺失");
        }
    }
}
