package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.exception.ApiException;
import com.melonhub.rbac.service.ddd.domain.model.WebhookEndpointAggregate;
import com.melonhub.rbac.service.ddd.domain.repository.PageSlice;
import com.melonhub.rbac.service.ddd.domain.repository.WebhookRepositoryPort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.annotation.Transactional;

/** MongoDB 订阅和投递外盒，按认领次数隔离过期的投递结果。 */
public class MongoWebhookRepository implements WebhookRepositoryPort {
    private static final String HOOKS = "webhooks";
    private static final String DELIVERIES = "webhookDeliveries";
    private static final String SEQUENCES = "webhookSequences";
    private final MongoTemplate mongo;

    public MongoWebhookRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public void initialize() {
        mongo.indexOps(HOOKS).createIndex(new Index().on("applicationId", Sort.Direction.ASC));
        mongo.indexOps(DELIVERIES).createIndex(new Index().on("status", Sort.Direction.ASC).on("nextAttemptAt", Sort.Direction.ASC));
        mongo.indexOps(DELIVERIES).createIndex(new Index().on("webhookId", Sort.Direction.ASC).on("status", Sort.Direction.ASC)
                .on("deliveredAt", Sort.Direction.DESC));
        for (String name : List.of(HOOKS, DELIVERIES, "platform")) mongo.upsert(byId(name), new Update().setOnInsert("value", 0L), SEQUENCES);
    }

    @Override public List<Map<String, Object>> webhooks(long app) {
        return mongo.find(query(where("applicationId").is(app)).with(Sort.by("_id")), Document.class, HOOKS).stream().map(hook -> {
            long id = number(hook, "_id");
            var row = webhookView(hook);
            row.put("pending", mongo.count(query(where("webhookId").is(id).and("status").is("PENDING")), DELIVERIES));
            row.put("failed", mongo.count(query(where("webhookId").is(id).and("status").is("FAILED")), DELIVERIES));
            Document last = mongo.findOne(query(where("webhookId").is(id).and("status").is("DELIVERED"))
                    .with(Sort.by(Sort.Direction.DESC, "deliveredAt")), Document.class, DELIVERIES);
            row.put("lastDeliveredAt", last == null ? null : last.getDate("deliveredAt"));
            return row;
        }).toList();
    }

    @Override public Optional<Map<String, Object>> webhookView(long id) {
        return Optional.ofNullable(mongo.findById(id, Document.class, HOOKS)).map(MongoWebhookRepository::webhookView);
    }

    @Override public Optional<WebhookEndpointAggregate> findWebhook(long id) {
        return Optional.ofNullable(mongo.findById(id, Document.class, HOOKS)).map(hook -> new WebhookEndpointAggregate(id,
                number(hook, "applicationId"), hook.getString("name"), hook.getString("url"), hook.getBoolean("enabled"),
                List.of(hook.getString("events").split(","))));
    }

    @Override public long createWebhook(long app, String name, String url, String secret, String events, boolean enabled, String actor) {
        if (mongo.updateFirst(byId(app), new Update().inc("webhookRevision", 1), "applications").getMatchedCount() == 0) {
            throw ApiException.missing("软件不存在");
        }
        long id = next(HOOKS);
        mongo.insert(new Document("_id", id).append("applicationId", app).append("name", name).append("url", url)
                .append("secret", secret).append("events", events).append("enabled", enabled).append("createdBy", actor)
                .append("createdAt", new Date()), HOOKS);
        return id;
    }

    @Override public int updateWebhook(long id, String name, String url, String events, boolean enabled) {
        return (int) mongo.updateFirst(byId(id), new Update().set("name", name).set("url", url).set("events", events)
                .set("enabled", enabled), HOOKS).getMatchedCount();
    }

    @Override public void updateWebhookSecret(long id, String secret) {
        mongo.updateFirst(byId(id), new Update().set("secret", secret), HOOKS);
    }

    @Override public void deleteWebhook(long id) {
        mongo.remove(byId(id), HOOKS);
        mongo.remove(query(where("webhookId").is(id)), DELIVERIES);
    }

    @Override public PageSlice deliveries(long id, int page, int size) {
        var filter = query(where("webhookId").is(id));
        long total = mongo.count(filter, DELIVERIES);
        var items = mongo.find(filter.with(Sort.by(Sort.Direction.DESC, "_id")).skip((long) (page - 1) * size).limit(size),
                Document.class, DELIVERIES).stream().map(row -> view(row, "eventId", "eventType", "status", "attempts",
                "nextAttemptAt", "lastStatus", "lastError", "createdAt", "deliveredAt")).toList();
        return new PageSlice(items, total);
    }

    @Override public void enqueueTest(long id, String payload) { enqueue(id, "webhook.test", payload); }

    @Override public void emit(long app, String type, String payload) {
        requireTransaction();
        Document transaction = mongo.findAndModify(query(where("_id").is(app)), new Update().inc("webhookRevision", 1),
                FindAndModifyOptions.options().returnNew(true), Document.class, "applications");
        if (transaction != null) enqueueMatching(query(where("enabled").is(true).and("applicationId").is(app)), type, payload);
    }

    @Override public void emitAll(String type, String payload) {
        requireTransaction();
        mongo.findAndModify(query(where("_id").is("platform")), new Update().inc("value", 1),
                FindAndModifyOptions.options().returnNew(true), Document.class, SEQUENCES);
        enqueueMatching(query(where("enabled").is(true)), type, payload);
    }

    private void enqueueMatching(Query filter, String type, String payload) {
        for (Document hook : mongo.find(filter, Document.class, HOOKS)) {
            List<String> events = List.of(hook.getString("events").split(","));
            if (events.contains("*") || events.contains(type)) enqueue(number(hook, "_id"), type, payload);
        }
    }

    private void enqueue(long hook, String type, String payload) {
        Date now = new Date();
        mongo.insert(new Document("_id", next(DELIVERIES)).append("webhookId", hook)
                .append("eventType", type).append("eventId", UUID.randomUUID().toString()).append("payload", payload)
                .append("attempts", 0).append("status", "PENDING").append("nextAttemptAt", now)
                .append("createdAt", now).append("lastError", ""), DELIVERIES);
    }

    @Override public void requeueStale(int maxAttempts) {
        mongo.updateMulti(query(where("status").is("SENDING").and("nextAttemptAt").lte(new Date()).and("attempts").gte(maxAttempts)),
                new Update().set("status", "FAILED").set("lastError", "Delivery lease expired after final attempt"), DELIVERIES);
        mongo.updateMulti(query(where("status").is("SENDING").and("nextAttemptAt").lte(new Date()).and("attempts").lt(maxAttempts)),
                new Update().set("status", "PENDING"), DELIVERIES);
    }

    @Override public List<DueDelivery> dueDeliveries(int limit) {
        List<Document> hooks = mongo.find(query(where("enabled").is(true)), Document.class, HOOKS);
        var byId = new java.util.HashMap<Long, Document>();
        for (Document hook : hooks) byId.put(number(hook, "_id"), hook);
        if (byId.isEmpty()) return List.of();
        return mongo.find(query(where("status").is("PENDING").and("nextAttemptAt").lte(new Date()).and("webhookId").in(byId.keySet()))
                .with(Sort.by("_id")).limit(limit), Document.class, DELIVERIES).stream().map(delivery -> {
            Document hook = byId.get(number(delivery, "webhookId"));
            return new DueDelivery(number(delivery, "_id"), delivery.getInteger("attempts"), hook.getString("url"),
                    hook.getString("secret"), delivery.getString("eventType"), delivery.getString("eventId"), delivery.getString("payload"));
        }).toList();
    }

    @Override
    @Transactional
    public int claimDelivery(long id, int expectedAttempts) {
        var pending = query(where("_id").is(id).and("attempts").is(expectedAttempts)
                .and("status").is("PENDING").and("nextAttemptAt").lte(new Date()));
        Document delivery = mongo.findOne(pending, Document.class, DELIVERIES);
        if (delivery == null || mongo.updateFirst(query(where("_id").is(number(delivery, "webhookId")).and("enabled").is(true)),
                new Update().inc("deliveryRevision", 1), HOOKS).getMatchedCount() == 0) return 0;
        return (int) mongo.updateFirst(pending, new Update().set("status", "SENDING").inc("attempts", 1)
                .set("nextAttemptAt", later(5)), DELIVERIES).getModifiedCount();
    }

    @Override public void releaseDelivery(long id, int attempt) {
        finish(id, attempt, new Update().set("status", "PENDING").inc("attempts", -1).set("nextAttemptAt", new Date()));
    }

    @Override public void markDelivered(long id, int attempt, int status) {
        finish(id, attempt, new Update().set("status", "DELIVERED").set("deliveredAt", new Date()).set("lastStatus", status).set("lastError", ""));
    }

    @Override public void scheduleRetry(long id, int attempt, int delayMinutes, Integer status, String error) {
        finish(id, attempt, new Update().set("status", "PENDING").set("nextAttemptAt", later(delayMinutes)).set("lastStatus", status).set("lastError", error));
    }

    @Override public void markFailed(long id, int attempt, Integer status, String error) {
        finish(id, attempt, new Update().set("status", "FAILED").set("lastStatus", status).set("lastError", error));
    }

    @Override public int purgeDeliveries(int days, int limit) {
        var expired = query(where("status").in("DELIVERED", "FAILED").and("createdAt").lt(Date.from(Instant.now().minus(days, ChronoUnit.DAYS))));
        var ids = mongo.find(expired.with(Sort.by("_id")).limit(limit), Document.class, DELIVERIES).stream()
                .map(row -> number(row, "_id")).toList();
        return ids.isEmpty() ? 0 : (int) mongo.remove(query(where("_id").in(ids)), DELIVERIES).getDeletedCount();
    }

    private void finish(long id, int attempt, Update change) {
        mongo.updateFirst(query(where("_id").is(id).and("status").is("SENDING").and("attempts").is(attempt)), change, DELIVERIES);
    }

    private long next(String name) {
        return number(mongo.findAndModify(byId(name), new Update().inc("value", 1),
                FindAndModifyOptions.options().returnNew(true), Document.class, SEQUENCES), "value");
    }

    private void requireTransaction() {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.hasResource(mongo.getMongoDatabaseFactory())) {
            throw new IllegalStateException("Webhook events must join the MongoDB write transaction");
        }
    }

    private static Map<String, Object> webhookView(Document hook) {
        return view(hook, "applicationId", "name", "url", "events", "enabled", "createdBy", "createdAt");
    }

    private static Map<String, Object> view(Document document, String... fields) {
        var row = new LinkedHashMap<String, Object>();
        row.put("id", number(document, "_id"));
        for (String field : fields) row.put(field, document.get(field));
        return row;
    }

    private static Date later(int minutes) { return Date.from(Instant.now().plus(minutes, ChronoUnit.MINUTES)); }
    private static Query byId(Object id) { return query(where("_id").is(id)); }
    private static long number(Document row, String field) { return row.get(field, Number.class).longValue(); }
}
