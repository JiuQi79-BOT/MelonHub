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

class R37_QueryAppliesFiltersAcrossMonthlyCollectionsUnitTest extends R37_MongoAuditLogUnitFixture {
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
