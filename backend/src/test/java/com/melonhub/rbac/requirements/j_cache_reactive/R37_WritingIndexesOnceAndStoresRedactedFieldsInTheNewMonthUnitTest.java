package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import java.util.Date;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;

class R37_WritingIndexesOnceAndStoresRedactedFieldsInTheNewMonthUnitTest extends R37_MongoAuditLogUnitFixture {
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
}
