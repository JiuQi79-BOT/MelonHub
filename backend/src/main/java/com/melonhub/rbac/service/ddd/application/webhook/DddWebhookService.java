package com.melonhub.rbac.service.ddd.application.webhook;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.ddd.domain.repository.PlatformGatewayPorts.DomainEventPublisher;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DDD 用例入口声明事务和生命周期，并转发业务操作。 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddWebhookService implements WebhookUseCase, DomainEventPublisher {
    private final DddWebhookCatalog catalog;

    /** 接收本策略的用例协调对象。 */
    public DddWebhookService(DddWebhookCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    @PreDestroy
    public void stopSenders() throws InterruptedException {
        catalog.stopSenders();
    }

    @Override
    public List<Map<String, Object>> webhooks(long app) {
        return catalog.webhooks(app);
    }

    @Override
    public Map<String, Object> webhook(long id) {
        return catalog.webhook(id);
    }

    @Override
    @Transactional
    public Map<String, Object> create(long app, Requests.Webhook body, String actor) {
        return catalog.create(app, body, actor);
    }

    @Override
    @Transactional
    public void update(long id, Requests.Webhook body, String actor) {
        catalog.update(id, body, actor);
    }

    @Override
    @Transactional
    public void delete(long id, String actor) {
        catalog.delete(id, actor);
    }

    @Override
    public Map<String, Object> deliveries(long id, int page, int size) {
        return catalog.deliveries(id, page, size);
    }

    @Override
    @Transactional
    public void test(long id, String actor) {
        catalog.test(id, actor);
    }

    @Override
    public void emit(long app, String type, Map<String, Object> data) {
        catalog.emit(app, type, data);
    }

    @Override
    public void emitAll(String type, Map<String, Object> data) {
        catalog.emitAll(type, data);
    }

    @Override
    @Scheduled(initialDelay = 10_000, fixedDelay = 5_000)
    public void scheduledDeliveries() {
        catalog.scheduledDeliveries();
    }

    @Override
    public void deliverNow() {
        catalog.deliverNow();
    }
}
