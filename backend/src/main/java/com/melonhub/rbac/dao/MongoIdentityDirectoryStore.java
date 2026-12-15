package com.melonhub.rbac.dao;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import com.melonhub.rbac.dao.IdentitySessionStore.UserRow;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 从 MongoDB 员工集合查询限定组织范围的目录。业务接口只获得工号和姓名等契约字段。 */
public class MongoIdentityDirectoryStore implements IdentityDirectoryStore {
    private static final String USERS = "users";
    private static final String DEPARTMENTS = "departments";
    private static final String MEMBERSHIPS = "memberships";

    private final MongoTemplate mongo;

    public MongoIdentityDirectoryStore(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public void initialize() {
        mongo.indexOps(DEPARTMENTS).createIndex(new Index().on("parentId", Sort.Direction.ASC).on("_id", Sort.Direction.ASC));
        mongo.indexOps(MEMBERSHIPS).createIndex(new Index().on("departmentId", Sort.Direction.ASC).on("userId", Sort.Direction.ASC));
    }

    @Override
    public List<UserRow> lockEnabledUsersByExternalIds(Collection<String> externalIds) {
        if (externalIds.isEmpty()) return List.of();
        if (!TransactionSynchronizationManager.hasResource(mongo.getMongoDatabaseFactory())) {
            throw new IllegalStateException("Locking MongoDB users requires a MongoDB transaction");
        }
        Query active = query(where("externalId").in(externalIds).and("enabled").is(true)).with(Sort.by("_id"));
        active.fields().include("externalId", "name");
        List<UserRow> result = new ArrayList<>();
        for (Document user : mongo.find(active, Document.class, USERS)) {
            long userId = number(user, "_id");
            if (mongo.updateFirst(query(where("_id").is(userId).and("enabled").is(true)),
                    new Update().inc("identityRevision", 1), USERS).getMatchedCount() == 1) {
                result.add(new UserRow(userId, user.getString("externalId"), user.getString("name")));
            }
        }
        return result;
    }

    @Override
    public Optional<Long> singleMembershipDepartment(long userId) {
        Query range = query(where("userId").is(userId)).limit(2);
        range.fields().include("departmentId");
        List<Document> departments = mongo.find(range, Document.class, MEMBERSHIPS);
        return departments.size() == 1 ? Optional.of(number(departments.get(0), "departmentId")) : Optional.empty();
    }

    @Override
    public boolean userBelongsToDepartment(long userId, long departmentId) {
        return mongo.exists(query(where("userId").is(userId).and("departmentId").is(departmentId)), MEMBERSHIPS);
    }

    @Override
    public boolean departmentExists(long departmentId) {
        return mongo.exists(query(where("_id").is(departmentId)), DEPARTMENTS);
    }

    @Override
    public boolean departmentsExist(Set<Long> departmentIds) {
        return departmentIds.isEmpty() || mongo.count(query(where("_id").in(departmentIds)), DEPARTMENTS) == departmentIds.size();
    }

    @Override
    public List<DepartmentRow> departments(String keyword, Long parentId, int page, int pageSize) {
        Query query = query(departmentFilter(keyword, parentId)).with(Sort.by("_id")).skip(offset(page, pageSize)).limit(pageSize);
        query.fields().include("code", "name", "parentId");
        List<Document> rows = mongo.find(query, Document.class, DEPARTMENTS);
        if (rows.isEmpty()) return List.of();

        List<Long> ids = rows.stream().map(row -> number(row, "_id")).toList();
        var parents = new HashSet<>(mongo.findDistinct(query(where("parentId").in(ids)), "parentId", DEPARTMENTS, Long.class));
        return rows.stream().map(row -> new DepartmentRow(number(row, "_id"), row.getString("code"), row.getString("name"),
                number(row, "parentId"), parents.contains(number(row, "_id")))).toList();
    }

    @Override
    public long departmentCount(String keyword, Long parentId) {
        return mongo.count(query(departmentFilter(keyword, parentId)), DEPARTMENTS);
    }

    @Override
    public List<DepartmentUserRow> departmentUsers(long departmentId, String keyword, int page, int pageSize) {
        Document department = mongo.findOne(query(where("_id").is(departmentId)), Document.class, DEPARTMENTS);
        if (department == null) return List.of();
        List<AggregationOperation> pipeline = memberFilter(departmentId, keyword);
        pipeline.add(Aggregation.sort(Sort.by("userId")));
        pipeline.add(Aggregation.skip(offset(page, pageSize)));
        pipeline.add(Aggregation.limit(pageSize));
        pipeline.add(Aggregation.project().and("user.externalId").as("externalId").and("user.name").as("name").andExclude("_id"));
        return mongo.aggregate(Aggregation.newAggregation(pipeline), MEMBERSHIPS, Document.class).getMappedResults()
                .stream().map(row -> new DepartmentUserRow(row.getString("externalId"), row.getString("externalId"),
                        row.getString("name"), departmentId, department.getString("name"))).toList();
    }

    @Override
    public long departmentUserCount(long departmentId, String keyword) {
        List<AggregationOperation> pipeline = memberFilter(departmentId, keyword);
        pipeline.add(Aggregation.count().as("total"));
        Document count = mongo.aggregate(Aggregation.newAggregation(pipeline), MEMBERSHIPS, Document.class).getUniqueMappedResult();
        return count == null ? 0 : number(count, "total");
    }

    private static List<AggregationOperation> memberFilter(long departmentId, String keyword) {
        Criteria user = where("user.enabled").is(true);
        if (keyword != null && !keyword.isBlank()) {
            Pattern pattern = searchPattern(keyword);
            user.orOperator(where("user.externalId").regex(pattern), where("user.name").regex(pattern));
        }
        return new ArrayList<>(List.of(Aggregation.match(where("departmentId").is(departmentId)),
                Aggregation.lookup(USERS, "userId", "_id", "user"), Aggregation.unwind("user"), Aggregation.match(user)));
    }

    private static Criteria departmentFilter(String keyword, Long parentId) {
        Criteria department = where("parentId").is(parentId);
        if (keyword != null && !keyword.isBlank()) {
            Pattern pattern = searchPattern(keyword);
            department.orOperator(where("code").regex(pattern), where("name").regex(pattern));
        }
        return department;
    }

    private static long offset(int page, int pageSize) { return (long) (page - 1) * pageSize; }

    private static Pattern searchPattern(String keyword) { return Pattern.compile(Pattern.quote(keyword.strip()), Pattern.CASE_INSENSITIVE); }

    private static Long number(Document document, String field) {
        Number value = document.get(field, Number.class);
        return value == null ? null : value.longValue();
    }
}
