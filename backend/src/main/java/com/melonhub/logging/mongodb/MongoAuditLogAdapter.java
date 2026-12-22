package com.melonhub.logging.mongodb;

import com.melonhub.rbac.service.port.audit.AuditLogEntry;
import com.melonhub.rbac.service.port.audit.AuditLogPort;
import com.melonhub.rbac.service.port.audit.AuditLogQuery;
import java.time.Instant;
import java.time.ZoneId;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** MongoDB 运行日志适配器，业务库不可用时由调用方吞掉日志异常。 */
public final class MongoAuditLogAdapter implements AuditLogPort {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy_MM").withZone(ZONE);
    private static final Pattern SENSITIVE = Pattern.compile("(?i)(password|token|name|phone)\\s*=\\s*[^\\s,;]+" );

    private final MongoTemplate mongo;
    private String indexedCollection;

    public MongoAuditLogAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public void record(AuditLogEntry entry) {
        String collection = collectionName(entry.timestamp());
        ensureIndexes(collection);
        Document document = new Document("timestamp", Date.from(entry.timestamp()))
                .append("level", entry.level())
                .append("layer", entry.layer())
                .append("className", entry.className())
                .append("methodName", entry.methodName())
                .append("durationMs", entry.durationMs())
                .append("exceptionType", entry.exceptionType())
                .append("requestId", entry.requestId())
                .append("route", "route".equals(entry.targetType()) ? entry.targetId() : null)
                .append("actorId", entry.actorId())
                .append("action", safeResult(entry.action()))
                .append("targetType", safeResult(entry.targetType()))
                .append("targetId", safeResult(entry.targetId()))
                .append("result", safeResult(entry.result()));
        mongo.insert(document, collection);
    }

    @Override
    public List<AuditLogEntry> query(AuditLogQuery query) {
        Instant from = query.from() == null ? Instant.now().minusSeconds(31L * 24 * 3600) : query.from();
        Instant to = query.to() == null ? Instant.now() : query.to();
        int limit = Math.multiplyExact(query.page(), query.size());
        List<AuditLogEntry> result = new ArrayList<>();
        YearMonth month = YearMonth.from(from.atZone(ZONE));
        YearMonth finalMonth = YearMonth.from(to.atZone(ZONE));
        while (!month.isAfter(finalMonth)) {
            String collection = "audit_" + month.format(DateTimeFormatter.ofPattern("yyyy_MM"));
            if (mongo.collectionExists(collection)) {
                Instant monthStart = month.atDay(1).atStartOfDay(ZONE).toInstant();
                Instant monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant();
                Instant lower = from.isAfter(monthStart) ? from : monthStart;
                Instant upper = to.isBefore(monthEnd) ? to : monthEnd;
                Criteria criteria = Criteria.where("timestamp").gte(Date.from(lower)).lt(Date.from(upper));
                if (query.requestId() != null && !query.requestId().isBlank()) criteria = criteria.and("requestId").is(query.requestId());
                if (query.actorId() != null) criteria = criteria.and("actorId").is(query.actorId());
                Query mongoQuery = new Query(criteria).with(Sort.by(Sort.Direction.DESC, "timestamp"))
                        .limit(limit);
                for (Document document : mongo.find(mongoQuery, Document.class, collection)) result.add(toEntry(document));
            }
            month = month.plusMonths(1);
        }
        result.sort(java.util.Comparator.comparing(AuditLogEntry::timestamp).reversed());
        int size = Math.max(1, Math.min(500, query.size()));
        int start = Math.min(result.size(), Math.max(0, query.page() - 1) * size);
        int end = Math.min(result.size(), start + size);
        return List.copyOf(result.subList(start, end));
    }

    /** 返回事件所在月份的集合名。 */
    public static String collectionName(Instant timestamp) {
        return "audit_" + MONTH.format(timestamp);
    }

    /** 清理可能来自异常文本的个人凭据字段。 */
    public static String safeResult(String value) {
        if (value == null) return null;
        return SENSITIVE.matcher(value).replaceAll(match -> match.group().replaceFirst("=[^=]*$", "=[REDACTED]"));
    }

    private synchronized void ensureIndexes(String collection) {
        if (collection.equals(indexedCollection)) return;
        mongo.indexOps(collection).createIndex(new Index().on("requestId", Sort.Direction.ASC));
        mongo.indexOps(collection).createIndex(new Index().on("actorId", Sort.Direction.ASC).on("timestamp", Sort.Direction.DESC));
        mongo.indexOps(collection).createIndex(new Index().on("timestamp", Sort.Direction.DESC));
        indexedCollection = collection;
    }

    private static AuditLogEntry toEntry(Document document) {
        return new AuditLogEntry(document.getDate("timestamp").toInstant(), document.getString("level"),
                document.getString("layer"), document.getString("className"), document.getString("methodName"),
                document.getLong("durationMs"), document.getString("exceptionType"), document.getString("requestId"),
                document.get("actorId", Number.class) == null ? null : document.get("actorId", Number.class).longValue(),
                document.getString("action"), document.getString("targetType"), document.getString("targetId"),
                document.getString("result"));
    }
}
