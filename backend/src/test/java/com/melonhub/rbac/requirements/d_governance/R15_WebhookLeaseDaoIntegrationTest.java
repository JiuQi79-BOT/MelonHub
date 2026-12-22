package com.melonhub.rbac.requirements.d_governance;

import static org.assertj.core.api.Assertions.assertThat;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dao.WebhookDao;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

/** Queue rules of the delivery table: retention, expired leases and claims by attempt count. 对应需求：R15（见 doc/requirements.md）。 */
@SpringBootTest
@Transactional
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class R15_WebhookLeaseDaoIntegrationTest {
    private static final String ACTOR = "test", APP_NAME = "Queue", APP_CODE = "q-";
    private static final String PENDING = "PENDING", SENDING = "SENDING", DELIVERED = "DELIVERED", FAILED = "FAILED";
    private static final Requests.Webhook SUBSCRIPTION = new Requests.Webhook(APP_NAME, "http://127.0.0.1:1/hook", null, List.of("*"), true);
    private static final int RETENTION_DAYS = 30, PURGE_BATCH = 5000, MAX_ATTEMPTS = 8, ACCEPTED = 200;
    private static final int OLD = 31, RECENT = 1, EXPIRED = -1, LIVE = 5;
    private static final int PENDING_ATTEMPT = 2, SENDING_ATTEMPT = 3, SUCCESS_ATTEMPT = 1;

    @Autowired JdbcTemplate db;
    @Autowired WebhookDao dao;
    @Autowired RbacUseCase r;
    @Autowired WebhookUseCase webhooks;
    long hook;

    @BeforeEach void setUp() {
        String suffix = Credentials.token().substring(0, 10);
        long app = ((Number) r.application(new Requests.Application(APP_NAME, APP_CODE + suffix, ""), ACTOR).get("id")).longValue();
        hook = ((Number) webhooks.create(app, SUBSCRIPTION, ACTOR).get("id")).longValue();
    }

    @DisplayName("R15 Webhook 保留期清理仅删终态记录并保留待发与在途投递")
    @Test void retentionPreservesPendingAndInFlightDeliveries() {
        long pending = insert(PENDING, PENDING_ATTEMPT, OLD, EXPIRED);
        long sending = insert(SENDING, SENDING_ATTEMPT, OLD, LIVE);
        long delivered = insert(DELIVERED, SUCCESS_ATTEMPT, OLD, EXPIRED);
        long failed = insert(FAILED, MAX_ATTEMPTS, OLD, EXPIRED);
        long recent = insert(DELIVERED, SUCCESS_ATTEMPT, RECENT, EXPIRED);

        assertThat(dao.purge(RETENTION_DAYS, PURGE_BATCH)).isGreaterThanOrEqualTo(2);
        assertThat(db.queryForList("SELECT id FROM webhook_deliveries WHERE webhook_id=? ORDER BY id", Long.class, hook))
                .containsExactly(pending, sending, recent).doesNotContain(delivered, failed);
        // The retained in-flight delivery can still record its outcome after cleanup.
        assertThat(dao.delivered(sending, SENDING_ATTEMPT, ACCEPTED)).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("R15 末次重试租约过期直接标记 FAILED 不再追加尝试")
    @ValueSource(ints = {SUCCESS_ATTEMPT, SENDING_ATTEMPT, MAX_ATTEMPTS})
    void expiredFinalAttemptFailsInsteadOfStartingAnotherAttempt(int maxAttempts) {
        long id = insert(SENDING, maxAttempts, RECENT, EXPIRED);
        dao.requeueStale(maxAttempts);

        assertThat(status(id)).isEqualTo(FAILED);
        assertThat(dao.claim(id, maxAttempts)).isZero();
        assertThat(dao.delivered(id, maxAttempts, ACCEPTED)).isZero();
        assertThat(db.queryForObject("SELECT attempts FROM webhook_deliveries WHERE id=?", Integer.class, id)).isEqualTo(maxAttempts);
        assertThat(db.queryForObject("SELECT last_error FROM webhook_deliveries WHERE id=?", String.class, id)).contains("lease expired");
    }

    @DisplayName("R15 非末次过期租约自动重试且未过期租约受保护")
    @Test void expiredEarlierAttemptRetriesWhileLiveLeaseIsPreserved() {
        long expired = insert(SENDING, SENDING_ATTEMPT, RECENT, EXPIRED);
        long live = insert(SENDING, SENDING_ATTEMPT, RECENT, LIVE);
        assertThat(dao.requeueStale(MAX_ATTEMPTS)).isGreaterThanOrEqualTo(1);

        assertThat(status(expired)).isEqualTo(PENDING);
        assertThat(dao.claim(expired, SENDING_ATTEMPT)).isEqualTo(1);
        assertThat(dao.delivered(expired, SENDING_ATTEMPT, ACCEPTED)).isZero();
        assertThat(dao.delivered(expired, SENDING_ATTEMPT + 1, ACCEPTED)).isEqualTo(1);
        assertThat(status(live)).isEqualTo(SENDING);
    }

    private long insert(String status, int attempts, int ageDays, int leaseMinutes) {
        db.update("INSERT INTO webhook_deliveries(webhook_id,event_id,event_type,payload,status,attempts,created_at,next_attempt_at) "
                + "VALUES (?,?,'webhook.test','{}',?,?,TIMESTAMPADD(DAY,-?,CURRENT_TIMESTAMP),TIMESTAMPADD(MINUTE,?,CURRENT_TIMESTAMP))",
                hook, UUID.randomUUID().toString(), status, attempts, ageDays, leaseMinutes);
        return db.queryForObject("SELECT MAX(id) FROM webhook_deliveries WHERE webhook_id=?", Long.class, hook);
    }

    private String status(long id) {
        return db.queryForObject("SELECT status FROM webhook_deliveries WHERE id=?", String.class, id);
    }
}
