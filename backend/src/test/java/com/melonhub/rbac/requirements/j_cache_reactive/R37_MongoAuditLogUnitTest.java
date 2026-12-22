package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.IndexDefinition;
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

    private static final Instant MONTH = Instant.parse("2026-12-31T16:00:00Z");
    private static final Instant OLDER = Instant.parse("2026-12-31T12:00:00Z");
    private static final Instant NEWER = Instant.parse("2027-01-01T12:00:00Z");
    private static final Instant FROM = Instant.parse("2026-12-30T00:00:00Z");
    private static final Instant TO = Instant.parse("2027-01-02T00:00:00Z");
    private static final String DEC = "audit_2026_12", JAN = "audit_2027_01";
    private static final String REQUEST = "request-1234", ROUTE = "/auth/me";
    private static final String RAW = "password=abc token=xyz name=张三 phone=13800000000";
    private static final String MASKED = "password=[REDACTED] token=[REDACTED] name=[REDACTED] phone=[REDACTED]";
    private static final long ACTOR = 42L, DURATION = 4L;
    private static final int FIRST = 1, SECOND = 2, EMPTY = 3, SIZE = 1;
    private static final AuditLogEntry ENTRY = new AuditLogEntry(MONTH, "INFO", "controller", "Controller",
            "read", DURATION, null, REQUEST, ACTOR, RAW, "route", ROUTE, RAW);

    @Test
    @DisplayName("R37 日志按 Asia/Shanghai 月份写入独立集合")
    void monthlyCollectionUsesShanghaiMonth() {
        assertThat(MongoAuditLogAdapter.collectionName(MONTH.minusMillis(1))).isEqualTo(DEC);
        assertThat(MongoAuditLogAdapter.collectionName(MONTH)).isEqualTo(JAN);
        assertThat(MongoAuditLogAdapter.collectionName(MONTH.plusMillis(1))).isEqualTo(JAN);
    }

    @Test void writingIndexesOnceAndStoresRedactedFieldsInTheNewMonth() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        IndexOperations indexes = mock(IndexOperations.class);
        when(mongo.indexOps(JAN)).thenReturn(indexes);
        MongoAuditLogAdapter adapter = new MongoAuditLogAdapter(mongo);
        adapter.record(ENTRY);
        adapter.record(ENTRY);
        verify(indexes, times(3)).createIndex(any(IndexDefinition.class));
        ArgumentCaptor<Document> writes = ArgumentCaptor.forClass(Document.class);
        verify(mongo, times(2)).insert(writes.capture(), eq(JAN));
        for (Document row : writes.getAllValues()) {
            assertThat(row).containsEntry("timestamp", Date.from(MONTH)).containsEntry("result", MASKED)
                    .containsEntry("action", MASKED).containsEntry("route", ROUTE).containsEntry("requestId", REQUEST)
                    .containsEntry("actorId", ACTOR).containsEntry("durationMs", DURATION);
        }
    }

    @Test void missingMonthDoesNotQueryOrCreateAnEmptyCollection() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        var filter = new AuditLogQuery(null, null, MONTH, TO, FIRST, SIZE);
        assertThat(new MongoAuditLogAdapter(mongo).query(filter)).isEmpty();
        verify(mongo).collectionExists(JAN);
        verify(mongo, never()).find(any(Query.class), eq(Document.class), anyString());
        verify(mongo, never()).indexOps(anyString());
    }

    @Test
    @DisplayName("R37 日志摘要过滤密码、令牌和个人字段")
    void sensitiveFieldsAreRemovedFromSummary() {
        assertThat(MongoAuditLogAdapter.safeResult(RAW)).isEqualTo(MASKED);
        assertThat(MongoAuditLogAdapter.safeResult(ROUTE)).isEqualTo(ROUTE);
        assertThat(MongoAuditLogAdapter.safeResult(null)).isNull();
    }

    @Test
    @DisplayName("R37 日志查询按月份切分并应用请求、操作人和时间条件")
    void queryAppliesFiltersAcrossMonthlyCollections() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        when(mongo.collectionExists(anyString())).thenReturn(true);
        when(mongo.find(any(Query.class), eq(Document.class), anyString())).thenAnswer(invocation -> {
            String collection = invocation.getArgument(2);
            Instant timestamp = collection.equals(DEC) ? OLDER : NEWER;
            return List.of(new Document("timestamp", Date.from(timestamp))
                    .append("level", "INFO").append("layer", "service").append("className", "RbacService")
                    .append("methodName", "check").append("durationMs", DURATION).append("requestId", REQUEST)
                    .append("actorId", ACTOR).append("action", "check").append("result", "OK"));
        });
        MongoAuditLogAdapter adapter = new MongoAuditLogAdapter(mongo);
        AuditLogQuery filter = new AuditLogQuery(REQUEST, ACTOR, FROM, TO, FIRST, SIZE);

        List<AuditLogEntry> result = adapter.query(filter);

        assertThat(result).hasSize(1).first().extracting(AuditLogEntry::timestamp)
                .isEqualTo(NEWER);
        ArgumentCaptor<Query> queries = ArgumentCaptor.forClass(Query.class);
        verify(mongo, times(2)).find(queries.capture(), eq(Document.class), anyString());
        int index = 0;
        for (Query query : queries.getAllValues()) {
            Document criteria = query.getQueryObject();
            assertThat(criteria.getString("requestId")).isEqualTo(REQUEST);
            assertThat(criteria.getLong("actorId")).isEqualTo(ACTOR);
            assertThat(criteria.get("timestamp", Document.class))
                    .containsEntry("$gte", Date.from(index == 0 ? FROM : MONTH))
                    .containsEntry("$lt", Date.from(index == 0 ? MONTH : TO));
            assertThat(query.getLimit()).isEqualTo(SIZE);
            assertThat(query.getSortObject()).containsEntry("timestamp", -1);
            index++;
        }
        assertThat(adapter.query(new AuditLogQuery(REQUEST, ACTOR, FROM, TO, SECOND, SIZE)))
                .extracting(AuditLogEntry::timestamp).containsExactly(OLDER);
        assertThat(adapter.query(new AuditLogQuery(REQUEST, ACTOR, FROM, TO, EMPTY, SIZE))).isEmpty();
    }
}
