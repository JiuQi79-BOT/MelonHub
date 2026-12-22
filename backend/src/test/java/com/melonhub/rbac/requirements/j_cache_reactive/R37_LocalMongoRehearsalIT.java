package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.logging.mongodb.MongoAuditLogAdapter;
import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import com.mongodb.client.MongoClients;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

/** 仅通过 -Dtest=R37_LocalMongoRehearsalIT 显式执行，连接地址固定为回环，库名每次独立。 */
class R37_LocalMongoRehearsalIT {
    private static final int PORT = Integer.getInteger("melonhub.test.mongo-port", 0);
    private static final String DB = "melonhub_r37_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String DEC = "audit_2026_12", JAN = "audit_2027_01";
    private static final String REQUEST = "test-r37", OTHER = "other", ROUTE = "/auth/me";
    private static final String SUMMARY = "password=example token=example", CLEAN = "password=[REDACTED] token=[REDACTED]";
    private static final long ACTOR = 1L, DIFFERENT = 2L, ELAPSED = 3L;
    private static final Instant CUT = Instant.parse("2026-12-31T16:00:00Z");
    private static final Instant BEFORE = CUT.minusMillis(1), AFTER = CUT.plusMillis(1);
    private static final int FIRST = 1, SECOND = 2, EMPTY = 3, PAGE_SIZE = 1;

    @Test void storesAndReadsRealMonthlyCollectionsAcrossYearBoundary() {
        assertThat(PORT).as("请指定本机临时 MongoDB 端口").isBetween(1, 65535);
        try (var client = MongoClients.create("mongodb://127.0.0.1:" + PORT
                + "/?directConnection=true&serverSelectionTimeoutMS=5000&connectTimeoutMS=3000")) {
            var template = new MongoTemplate(client, DB);
            var adapter = new MongoAuditLogAdapter(template);
            assertThat(template.getCollectionNames()).isEmpty();
            try {
                assertThat(adapter.query(page(FIRST))).isEmpty();
                adapter.record(row(BEFORE, REQUEST, ACTOR));
                adapter.record(row(CUT, REQUEST, ACTOR));
                adapter.record(row(AFTER, REQUEST, ACTOR));
                adapter.record(row(CUT, OTHER, ACTOR));
                adapter.record(row(CUT, REQUEST, DIFFERENT));
                assertThat(template.getCollectionNames()).containsExactlyInAnyOrder(DEC, JAN);
                assertThat(template.getCollection(DEC).countDocuments()).isOne();
                assertThat(template.getCollection(JAN).countDocuments()).isEqualTo(4);
                for (String collection : java.util.List.of(DEC, JAN)) {
                    assertThat(template.indexOps(collection).getIndexInfo())
                            .extracting(index -> index.getName())
                            .contains("requestId_1", "actorId_1_timestamp_-1", "timestamp_-1");
                    for (var doc : template.getCollection(collection).find()) {
                        assertThat(doc).containsEntry("route", ROUTE).containsEntry("result", CLEAN);
                    }
                }
                assertThat(adapter.query(page(FIRST))).extracting(AuditLogEntry::timestamp).containsExactly(CUT);
                assertThat(adapter.query(page(SECOND))).extracting(AuditLogEntry::timestamp).containsExactly(BEFORE);
                assertThat(adapter.query(page(EMPTY))).isEmpty();
            } finally {
                client.getDatabase(DB).drop();
            }
        }
    }

    private static AuditLogQuery page(int page) {
        return new AuditLogQuery(REQUEST, ACTOR, BEFORE, AFTER, page, PAGE_SIZE);
    }

    private static AuditLogEntry row(Instant at, String request, long actor) {
        return new AuditLogEntry(at, "INFO", "controller", "Identity", "me", ELAPSED, null,
                request, actor, "read", "route", ROUTE, SUMMARY);
    }
}
