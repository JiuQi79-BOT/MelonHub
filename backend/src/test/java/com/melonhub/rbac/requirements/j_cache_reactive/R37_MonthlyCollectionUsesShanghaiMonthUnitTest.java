package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R37 独立用例。 */
class R37_MonthlyCollectionUsesShanghaiMonthUnitTest extends R37_MongoAuditLogUnitFixture {
    @Test
    @DisplayName("R37 日志按 Asia/Shanghai 月份写入独立集合")
    void monthlyCollectionUsesShanghaiMonth() {
        assertThat(MongoAuditLogAdapter.collectionName(Instant.parse("2026-12-31T16:30:00Z")))
                .isEqualTo("audit_2027_01");
    }
}
