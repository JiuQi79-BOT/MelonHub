package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R37_MonthlyCollectionUsesShanghaiMonthUnitTest extends R37_MongoAuditLogUnitFixture {
    @Test
    @DisplayName("R37 日志按 Asia/Shanghai 月份写入独立集合")
    void monthlyCollectionUsesShanghaiMonth() {
        assertThat(MongoAuditLogAdapter.collectionName(MONTH.minusMillis(1))).isEqualTo(DEC);
        assertThat(MongoAuditLogAdapter.collectionName(MONTH)).isEqualTo(JAN);
        assertThat(MongoAuditLogAdapter.collectionName(MONTH.plusMillis(1))).isEqualTo(JAN);
    }
}
