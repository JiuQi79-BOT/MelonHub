package com.melonhub.rbac.service.fullpower.application.webhook;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.fullpower.domain.model.WebhookEndpointAggregate;
import com.melonhub.rbac.service.fullpower.domain.repository.PlatformGatewayPorts.DomainEventPublisher;
import com.melonhub.rbac.service.fullpower.domain.value.WebhookSignature;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：Webhook 订阅管理、事务外盒发信与并发签名投递。
 * 事件白名单、停用测试保护和重试/终态状态机由 {@link WebhookEndpointAggregate} 与 {@link WebhookSignature} 守护。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public class FullPowerWebhookService implements WebhookUseCase, DomainEventPublisher {
    private final WebhookCatalogService catalog;

    public FullPowerWebhookService(WebhookCatalogService catalog) {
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
