package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

class R37_MissingMonthDoesNotQueryOrCreateAnEmptyCollectionUnitTest extends R37_MongoAuditLogUnitFixture {
    @Test void missingMonthDoesNotQueryOrCreateAnEmptyCollection() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        var filter = new AuditLogQuery(null, null, MONTH, TO, FIRST, SIZE);
        assertThat(new MongoAuditLogAdapter(mongo).query(filter)).isEmpty();
        verify(mongo).collectionExists(JAN);
        verify(mongo, never()).find(any(Query.class), eq(Document.class), anyString());
        verify(mongo, never()).indexOps(anyString());
    }
}
