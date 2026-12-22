package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R37_SensitiveFieldsAreRemovedFromSummaryUnitTest extends R37_MongoAuditLogUnitFixture {
    @Test
    @DisplayName("R37 日志摘要过滤密码、令牌和个人字段")
    void sensitiveFieldsAreRemovedFromSummary() {
        assertThat(MongoAuditLogAdapter.safeResult(RAW)).isEqualTo(MASKED);
        assertThat(MongoAuditLogAdapter.safeResult(ROUTE)).isEqualTo(ROUTE);
        assertThat(MongoAuditLogAdapter.safeResult(null)).isNull();
    }
}
