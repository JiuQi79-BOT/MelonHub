package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.service.ddd.domain.value.AuditCanonicalizer;
import com.melonhub.rbac.service.port.AuditWriter;
import com.melonhub.rbac.service.port.RbacUseCase;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** MongoDB 课程审计仓库，在同一事务内完成幂等判断、封存和更新链尾。 */
public class MongoCourseAuditStore implements CourseAuditStore, AuditWriter {
    private static final String EVENTS = "auditEvents";
    private static final String SEALS = "auditSeals";
    private static final List<String> TYPES = List.of("score_changed", "group_changed", "milestone_changed", "roster_changed");

    private final MongoTemplate mongo;
    private final AuthorizationStore applications;
    private final IdentitySessionStore users;

    public MongoCourseAuditStore(MongoTemplate mongo, AuthorizationStore applications, IdentitySessionStore users) {
        this.mongo = mongo;
        this.applications = applications;
        this.users = users;
    }

    public void initialize() {
        mongo.indexOps(EVENTS).createIndex(new Index().on("applicationId", Sort.Direction.ASC).on("requestId", Sort.Direction.ASC)
                .unique().partial(PartialIndexFilter.of(where("requestId").type(2))));
        mongo.indexOps(EVENTS).createIndex(new Index().on("applicationId", Sort.Direction.ASC)
                .on("departmentId", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC).on("_id", Sort.Direction.DESC));
        mongo.indexOps(EVENTS).createIndex(new Index().on("createdAt", Sort.Direction.DESC).on("_id", Sort.Direction.DESC));
        mongo.upsert(query(where("_id").is("chain")), new Update().setOnInsert("lastSequence", 0L)
                .setOnInsert("lastHash", AuditCanonicalizer.GENESIS).setOnInsert("revision", 0L), SEALS);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> events(Long department, Long application, Collection<Long> departments, Collection<Long> apps,
                                      String actor, String action, String keyword, LocalDate from, LocalDate to, int page, int size) {
        Query filter = new Query();
        addScope(filter, "departmentId", department, departments);
        addScope(filter, "applicationId", application, apps);
        if (actor != null && !actor.isBlank()) filter.addCriteria(where("actor").regex(literal(actor)));
        if (action != null && !action.isBlank()) filter.addCriteria(where("action").is(action));
        if (keyword != null && !keyword.isBlank()) {
            Pattern pattern = literal(keyword);
            filter.addCriteria(new Criteria().orOperator(where("target").regex(pattern), where("detail").regex(pattern)));
        }
        if (from != null || to != null) {
            ZoneId zone = ZoneId.of("Asia/Shanghai");
            Criteria createdAt = where("createdAt");
            if (from != null) createdAt.gte(Date.from(from.atStartOfDay(zone).toInstant()));
            if (to != null) createdAt.lt(Date.from(to.plusDays(1).atStartOfDay(zone).toInstant()));
            filter.addCriteria(createdAt);
        }
        long total = mongo.count(filter, EVENTS);
        return RbacUseCase.page(mongo.find(filter.with(Sort.by(Sort.Direction.DESC, "createdAt", "_id"))
                .skip((long) (page - 1) * size).limit(size), Document.class, EVENTS).stream().map(this::eventView).toList(), total, page, size);
    }

    public Map<String, Object> state() {
        Document tail = mongo.findById("chain", Document.class, SEALS);
        long last = number(tail, "lastSequence");
        long count = mongo.count(new Query(), EVENTS);
        var result = new LinkedHashMap<String, Object>();
        result.put("lastId", last);
        result.put("lastSeq", last);
        result.put("lastHash", tail.getString("lastHash"));
        result.put("sealedCount", count);
        result.put("anchorSeq", 0);
        result.put("unsealed", 0);
        result.put("total", count);
        result.put("updatedAt", tail.getDate("updatedAt"));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> verify(Long from, int limit) {
        var seal = state();
        long tail = (long) seal.get("lastSeq");
        long start = from == null ? 1 : Math.max(1, from);
        Document preceding = start > 1 && start <= tail ? mongo.findById(start - 1, Document.class, EVENTS) : null;
        String previous = start == 1 ? AuditCanonicalizer.GENESIS : preceding == null ? null : preceding.getString("chainHash");
        List<Document> events = mongo.find(query(where("_id").gte(start)).with(Sort.by("_id")).limit(limit), Document.class, EVENTS);
        long next = start;
        String problem = null;
        for (Document event : events) {
            if (!Objects.equals(number(event, "_id"), next) || !Objects.equals(number(event, "sealSequence"), next)
                    || !AuditCanonicalizer.constantTimeEquals(previous, event.getString("previousHash"))) {
                problem = "LINK_BROKEN";
                break;
            }
            Date createdAt = event.getDate("createdAt");
            if (createdAt == null) {
                problem = "MODIFIED";
                break;
            }
            String calculated = AuditCanonicalizer.chainHash(previous, next, 1, 1, next, event.getString("actor"),
                    event.getString("action"), event.getString("target"), number(event, "departmentId"), number(event, "applicationId"),
                    event.getString("detail"), event.getString("sourceIp"), createdAt.toInstant().getEpochSecond(),
                    event.getString("requestId"), event.getString("identityType"), event.getString("identityObjectType"), event.getString("identityObjectId"));
            if (!AuditCanonicalizer.constantTimeEquals(calculated, event.getString("chainHash"))) {
                problem = "MODIFIED";
                break;
            }
            previous = calculated;
            next++;
        }
        long checked = next - start;
        if (problem == null && ((checked < limit && next <= tail) || next > tail + 1 && checked > 0)) problem = "TAIL_MISSING";
        if (problem == null && (checked > 0 || tail == 0 && start == 1) && next == tail + 1
                && !AuditCanonicalizer.constantTimeEquals(previous, (String) seal.get("lastHash"))) {
            problem = "TAIL_MISSING";
        }
        boolean complete = problem == null && next > tail;
        var result = new LinkedHashMap<String, Object>();
        result.put("ok", problem == null);
        result.put("problem", problem);
        result.put("checked", checked);
        result.put("firstSeq", checked == 0 ? null : start);
        result.put("firstId", checked == 0 ? null : start);
        result.put("lastSeq", checked == 0 ? null : next - 1);
        result.put("lastId", checked == 0 ? null : next - 1);
        result.put("brokenAt", problem == null ? null : next);
        result.put("brokenSeq", problem == null ? null : next);
        result.put("complete", complete);
        result.put("nextSeq", !complete && problem == null ? next : null);
        result.put("seal", seal);
        return result;
    }

    private static void addScope(Query filter, String key, Long requested, Collection<Long> allowed) {
        if (requested != null && (allowed == null || allowed.contains(requested))) filter.addCriteria(where(key).is(requested));
        else if (allowed != null) filter.addCriteria(where(key).in(requested == null ? allowed : List.of()));
    }

    private Map<String, Object> eventView(Document event) {
        var row = new LinkedHashMap<String, Object>();
        for (String key : List.of("actor", "action", "target", "detail", "sourceIp", "createdAt", "departmentId", "applicationId")) {
            row.put(key, event.get(key));
        }
        row.put("id", number(event, "_id"));
        row.put("departmentName", name(number(event, "departmentId"), "departments"));
        row.put("applicationName", name(number(event, "applicationId"), "applications"));
        return row;
    }

    private String name(Long id, String collection) {
        Document row = id == null ? null : mongo.findById(id, Document.class, collection);
        return row == null ? null : row.getString("name");
    }

    @Override
    public RbacDao.Page courseAuditEvents(String applicationCode, List<Long> departments, String actor, Long actorId,
                                        String target, Instant from, Instant to, int page, int pageSize) {
        Long app = applications.applicationId(applicationCode).orElse(null);
        if (app == null || departments.isEmpty()) return new RbacDao.Page(List.of(), 0);
        Criteria scope = where("applicationId").is(app).and("departmentId").in(departments).and("identityType").in(TYPES);
        if (target != null && !target.isBlank()) scope.and("target").regex(literal(target));
        if (from != null || to != null) {
            Criteria created = scope.and("createdAt");
            if (from != null) created.gte(Date.from(from));
            if (to != null) created.lte(Date.from(to));
        }
        var pipeline = new ArrayList<AggregationOperation>();
        pipeline.add(Aggregation.match(scope));
        pipeline.add(Aggregation.lookup("users", "actor", "externalId", "actorUser"));
        pipeline.add(Aggregation.unwind("actorUser", true));
        if (actorId != null) pipeline.add(Aggregation.match(where("actorUser._id").is(actorId)));
        if (actor != null && !actor.isBlank()) {
            Pattern text = literal(actor);
            pipeline.add(Aggregation.match(new Criteria().orOperator(where("actor").regex(text), where("actorUser.name").regex(text))));
        }
        var bounds = new ArrayList<>(pipeline);
        bounds.add(Aggregation.count().as("total"));
        Document count = mongo.aggregate(Aggregation.newAggregation(bounds), EVENTS, Document.class).getUniqueMappedResult();
        if (count == null) return new RbacDao.Page(List.of(), 0);
        pipeline.add(Aggregation.sort(Sort.by(Sort.Direction.DESC, "createdAt", "_id")));
        pipeline.add(Aggregation.skip((long) (page - 1) * pageSize));
        pipeline.add(Aggregation.limit(pageSize));
        pipeline.add(Aggregation.project("createdAt", "identityType", "target", "actor", "identityObjectType", "identityObjectId", "detail")
                .and("actorUser._id").as("actorId").and("actorUser.name").as("actorName"));
        List<Map<String, Object>> items = mongo.aggregate(Aggregation.newAggregation(pipeline), EVENTS, Document.class)
                .getMappedResults().stream().map(MongoCourseAuditStore::row).toList();
        return new RbacDao.Page(items, number(count, "total"));
    }

    @Override
    public Event recordCourseAudit(long userId, long applicationId, Long departmentId, String requestId, String type,
                                  String objectType, String objectId, String target, String before, String after) {
        Document tail = lockSeal();
        Document existing = mongo.findOne(query(where("applicationId").is(applicationId).and("requestId").is(requestId)), Document.class, EVENTS);
        if (existing != null) return event(existing);

        var user = users.userById(userId).orElse(null);
        if (user == null) return null;
        String action = "COURSE_AUDIT_" + type.toUpperCase(Locale.ROOT);
        String detail = "objectType=" + objectType + "; objectId=" + objectId + "; before=" + before + "; after=" + after;
        return event(append(tail, user.externalId(), action, target, departmentId, applicationId, detail, requestId, type, objectType, objectId));
    }

    @Override
    public void audit(String actor, String action, String target, Long department, Long app, String detail) {
        append(lockSeal(), actor, action, target, department, app, detail, null, null, null, null);
    }

    private Document lockSeal() {
        if (!TransactionSynchronizationManager.hasResource(mongo.getMongoDatabaseFactory())) {
            throw new IllegalStateException("MongoDB audit writes require a MongoDB transaction");
        }
        var seal = query(where("_id").is("chain"));
        Document tail = mongo.findAndModify(seal, new Update().inc("revision", 1), FindAndModifyOptions.options().returnNew(true),
                Document.class, SEALS);
        if (tail == null) throw new IllegalStateException("MongoDB audit seal has not been initialized");
        return tail;
    }

    private Document append(Document tail, String actor, String action, String target, Long departmentId, Long applicationId,
                            String detail, String requestId, String type, String objectType, String objectId) {
        long next = number(tail, "lastSequence") + 1;
        String previousHash = tail.getString("lastHash");
        Instant at = Instant.ofEpochMilli(Instant.now().toEpochMilli());
        String hash = AuditCanonicalizer.chainHash(previousHash, next, 1, 1, next, actor, action, target,
                departmentId, applicationId, detail, "", at.getEpochSecond(), requestId, type, objectType, objectId);
        Document entry = new Document("_id", next).append("createdAt", Date.from(at)).append("actor", actor)
                .append("action", action).append("target", target).append("applicationId", applicationId).append("departmentId", departmentId)
                .append("requestId", requestId).append("identityType", type).append("identityObjectType", objectType)
                .append("identityObjectId", objectId).append("detail", detail).append("sourceIp", "")
                .append("sealSequence", next).append("previousHash", previousHash).append("chainHash", hash);
        mongo.insert(entry, EVENTS);
        mongo.updateFirst(query(where("_id").is("chain")), new Update().set("lastSequence", next).set("lastHash", hash)
                .set("updatedAt", Date.from(at)), SEALS);
        return entry;
    }

    private static Pattern literal(String keyword) { return Pattern.compile(Pattern.quote(keyword.strip()), Pattern.CASE_INSENSITIVE); }

    private static Long number(Document document, String field) {
        Number value = document.get(field, Number.class);
        return value == null ? null : value.longValue();
    }

    private static Event event(Document row) {
        return new Event(number(row, "_id"), row.getDate("createdAt").toInstant(), row.getString("actor"), number(row, "departmentId"),
                row.getString("identityType"), row.getString("identityObjectType"), row.getString("identityObjectId"),
                row.getString("target"), row.getString("detail"));
    }

    private static Map<String, Object> row(Document audit) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", number(audit, "_id"));
        row.put("at", Timestamp.from(audit.getDate("createdAt").toInstant()));
        row.put("actorNo", audit.getString("actor"));
        row.put("actorId", number(audit, "actorId"));
        row.put("actorName", audit.getString("actorName"));
        row.put("type", audit.getString("identityType"));
        row.put("target", audit.getString("target"));
        row.put("objectType", audit.getString("identityObjectType"));
        row.put("objectId", audit.getString("identityObjectId"));
        row.put("detail", audit.getString("detail"));
        return row;
    }
}
