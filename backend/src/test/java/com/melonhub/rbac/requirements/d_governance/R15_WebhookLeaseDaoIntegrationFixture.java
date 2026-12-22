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
abstract class R15_WebhookLeaseDaoIntegrationFixture {
    @Autowired JdbcTemplate db;
    @Autowired WebhookDao dao;
    @Autowired RbacUseCase r;
    @Autowired WebhookUseCase webhooks;
    long hook;

    @BeforeEach void setUp() {
        String suffix = Credentials.token().substring(0, 10);
        long app = ((Number) r.application(new Requests.Application("Queue", "q-" + suffix, ""), "test").get("id")).longValue();
        hook = ((Number) webhooks.create(app, new Requests.Webhook("Queue", "http://127.0.0.1:1/hook", null, List.of("*"), true), "test")
                .get("id")).longValue();
    }

    long insert(String status, int attempts, int ageDays, int leaseMinutes) {
        db.update("INSERT INTO webhook_deliveries(webhook_id,event_id,event_type,payload,status,attempts,created_at,next_attempt_at) "
                + "VALUES (?,?,'webhook.test','{}',?,?,TIMESTAMPADD(DAY,-?,CURRENT_TIMESTAMP),TIMESTAMPADD(MINUTE,?,CURRENT_TIMESTAMP))",
                hook, UUID.randomUUID().toString(), status, attempts, ageDays, leaseMinutes);
        return db.queryForObject("SELECT MAX(id) FROM webhook_deliveries WHERE webhook_id=?", Long.class, hook);
    }

    String status(long id) {
        return db.queryForObject("SELECT status FROM webhook_deliveries WHERE id=?", String.class, id);
    }
}
