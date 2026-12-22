package com.melonhub.rbac.requirements.d_governance;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dao.WebhookDao;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
abstract class R15_WebhookLeaseDaoIntegrationFixture {
    protected static final String ACTOR = "test", APP_NAME = "Queue", APP_CODE = "q-";
    protected static final String PENDING = "PENDING", SENDING = "SENDING", DELIVERED = "DELIVERED", FAILED = "FAILED";
    protected static final Requests.Webhook SUBSCRIPTION = new Requests.Webhook(APP_NAME, "http://127.0.0.1:1/hook", null, List.of("*"), true);
    protected static final int RETENTION_DAYS = 30, PURGE_BATCH = 5000, MAX_ATTEMPTS = 8, ACCEPTED = 200;
    protected static final int OLD = 31, RECENT = 1, EXPIRED = -1, LIVE = 5;
    protected static final int PENDING_ATTEMPT = 2, SENDING_ATTEMPT = 3, SUCCESS_ATTEMPT = 1;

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

    protected long insert(String status, int attempts, int ageDays, int leaseMinutes) {
        db.update("INSERT INTO webhook_deliveries(webhook_id,event_id,event_type,payload,status,attempts,created_at,next_attempt_at) "
                + "VALUES (?,?,'webhook.test','{}',?,?,TIMESTAMPADD(DAY,-?,CURRENT_TIMESTAMP),TIMESTAMPADD(MINUTE,?,CURRENT_TIMESTAMP))",
                hook, UUID.randomUUID().toString(), status, attempts, ageDays, leaseMinutes);
        return db.queryForObject("SELECT MAX(id) FROM webhook_deliveries WHERE webhook_id=?", Long.class, hook);
    }

    protected String status(long id) {
        return db.queryForObject("SELECT status FROM webhook_deliveries WHERE id=?", String.class, id);
    }
}
