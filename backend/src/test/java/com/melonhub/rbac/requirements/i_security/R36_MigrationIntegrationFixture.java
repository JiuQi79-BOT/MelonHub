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
abstract class R36_MigrationIntegrationFixture extends RbacIntegrationSupport {
    static final String FIRST = "01234567890123456789012345678901";
    static final String SECOND = "23456789012345678901234567890123";
    @Value("${spring.datasource.url}") String url;
    @Value("${spring.datasource.username}") String username;
    @Value("${spring.datasource.password}") String password;

    RecordProtection keys(int version, int old) {
        String key = version == 1 ? FIRST : SECOND;
        return new RecordProtection(new FieldCipher(key), new RecordSigner(key), version, old, FIRST, FIRST);
    }

    String value(Statement sql, String query) throws Exception {
        try (ResultSet rows = sql.executeQuery(query)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }

}
