package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** R37 MongoDB 日志集合命名和敏感字段过滤的纯单元测试。 */
class R37_MongoAuditLogUnitTest {

    @Test
    @DisplayName("R37 日志按 Asia/Shanghai 月份写入独立集合")
    void monthlyCollectionUsesShanghaiMonth() {
        assertThat(MongoAuditLogAdapter.collectionName(Instant.parse("2026-12-31T16:30:00Z")))
                .isEqualTo("audit_2027_01");
    }

    @Test
    @DisplayName("R37 日志摘要过滤密码、令牌和个人字段")
    void sensitiveFieldsAreRemovedFromSummary() {
        assertThat(MongoAuditLogAdapter.safeResult("password=abc token=xyz name=张三 phone=13800000000"))
                .isEqualTo("password=[REDACTED] token=[REDACTED] name=[REDACTED] phone=[REDACTED]");
    }

    @Test
    @DisplayName("R37 日志查询按月份切分并应用请求、操作人和时间条件")
    void queryAppliesFiltersAcrossMonthlyCollections() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        when(mongo.collectionExists(anyString())).thenReturn(true);
        when(mongo.find(any(Query.class), eq(Document.class), anyString())).thenAnswer(invocation -> {
            String collection = invocation.getArgument(2);
            Instant timestamp = collection.endsWith("2026_12")
                    ? Instant.parse("2026-12-31T12:00:00Z") : Instant.parse("2027-01-01T12:00:00Z");
            return List.of(new Document("timestamp", Date.from(timestamp))
                    .append("level", "INFO").append("layer", "service").append("className", "RbacService")
                    .append("methodName", "check").append("durationMs", 4L).append("requestId", "request-1234")
                    .append("actorId", 42L).append("action", "check").append("result", "OK"));
        });
        MongoAuditLogAdapter adapter = new MongoAuditLogAdapter(mongo);
        AuditLogQuery filter = new AuditLogQuery("request-1234", 42L,
                Instant.parse("2026-12-30T00:00:00Z"), Instant.parse("2027-01-02T00:00:00Z"), 1, 1);

        List<AuditLogEntry> result = adapter.query(filter);

        assertThat(result).hasSize(1).first().extracting(AuditLogEntry::timestamp)
                .isEqualTo(Instant.parse("2027-01-01T12:00:00Z"));
        ArgumentCaptor<Query> queries = ArgumentCaptor.forClass(Query.class);
        verify(mongo, times(2)).find(queries.capture(), eq(Document.class), anyString());
        for (Query query : queries.getAllValues()) {
            Document criteria = query.getQueryObject();
            assertThat(criteria.getString("requestId")).isEqualTo("request-1234");
            assertThat(criteria.getLong("actorId")).isEqualTo(42L);
            assertThat(criteria.get("timestamp")).isInstanceOf(Document.class);
        }
    }
}
