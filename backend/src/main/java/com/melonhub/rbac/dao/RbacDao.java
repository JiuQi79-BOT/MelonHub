package com.melonhub.rbac.dao;

import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.error.ApiException;

import com.melonhub.rbac.service.port.common.Visibility;

import com.melonhub.rbac.dao.Jpql.Where;
import jakarta.persistence.Query;

import com.melonhub.rbac.service.port.authorization.AuthorizationSubjects;

import com.melonhub.rbac.entity.Application;
import com.melonhub.rbac.entity.ApplicationKey;
import com.melonhub.rbac.entity.AuditEvent;
import com.melonhub.rbac.entity.Department;
import com.melonhub.rbac.entity.Membership;
import com.melonhub.rbac.entity.MembershipId;
import com.melonhub.rbac.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Departments, applications and keys, users and memberships, roles, permissions and assignments, audit records and
 * the console reports. Every method runs in a transaction (joining the caller's) and writes reach the database before
 * it returns. Locking reads take the latest committed rows, as the SELECT ... FOR UPDATE/FOR SHARE they replace did:
 * the persistence context is cleared first so no entity read earlier in the transaction hides a newer row.
 */
@Repository
@Transactional
public class RbacDao implements AuthorizationSubjects {
    @org.springframework.beans.factory.annotation.Autowired
    private com.melonhub.rbac.security.integrity.RecordProtection protection;

    public record Page(List<Map<String,Object>> items, long total) {}
    /** visible limits the rows to the operator's applications and departments; records without a department need both unlimited. */
    public record AuditFilter(Long departmentId, Long applicationId, Visibility visible, String actor,
                              String action, String keyword, Timestamp from, Timestamp to) {}

    @org.springframework.beans.factory.annotation.Autowired private com.melonhub.rbac.security.integrity.SignedRows signatures;
    private final EntityManager em;
    public RbacDao(EntityManager em) { this.em = em; }

    private static long number(Object value) { return ((Number) value).longValue(); }

    // ---- helpers ----
    private int update(String jpql, Object... namedValues) {
        em.flush();
        Query query = em.createQuery(jpql);
        for (int i = 0; i < namedValues.length; i += 2) query.setParameter((String) namedValues[i], namedValues[i + 1]);
        int changed = query.executeUpdate();
        em.clear();
        return changed;
    }
    private long count(String jpql, Object... namedValues) {
        TypedQuery<Long> query = em.createQuery(jpql, Long.class);
        for (int i = 0; i < namedValues.length; i += 2) query.setParameter((String) namedValues[i], namedValues[i + 1]);
        return query.getSingleResult();
    }
    private <T> TypedQuery<T> query(String jpql, Class<T> type, Object... namedValues) {
        TypedQuery<T> query = em.createQuery(jpql, type);
        for (int i = 0; i < namedValues.length; i += 2) query.setParameter((String) namedValues[i], namedValues[i + 1]);
        return query;
    }
    private List<Map<String,Object>> rows(String jpql, Object... namedValues) { return Jpql.rows(query(jpql, Tuple.class, namedValues).getResultList()); }
    /** A locking read of the latest committed rows (see the class comment). */
    private <T> List<T> lockedRead(TypedQuery<T> query, LockModeType mode) {
        em.flush();
        em.clear();
        return query.setLockMode(mode).getResultList();
    }
    private <T> T persisted(T entity) {
        em.persist(entity);
        em.flush();
        if (entity instanceof User) {
            signatures.beforeWrite(entity);
            em.flush();
        }
        return entity;
    }
    /** Adds a count per id, read with one grouped query, to each row under the given key. */
    private void attachCounts(List<Map<String,Object>> rows, String key, String groupedJpql) {
        if (rows.isEmpty()) return;
        HashMap<Long, Long> counts = new HashMap<Long,Long>();
        for (Tuple tuple : query(groupedJpql, Tuple.class, "ids", rows.stream().map(r -> (Long) r.get("id")).toList()).getResultList())
            counts.put(tuple.get(0, Long.class), tuple.get(1, Long.class));
        for (Map<String, Object> row : rows) row.put(key, counts.getOrDefault((Long) row.get("id"), 0L));
    }
    /** A LIKE pattern for the search methods; they match it with escape '!'. */
    public static String like(String keyword) { return Jpql.like(keyword); }
    private static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }

    public boolean healthy() { return Integer.valueOf(1).equals(query("select 1 from AuditSeal s where s.id = 1", Integer.class).getSingleResult()); }
    public void audit(String actor, String action, String target, Long department, Long app, String detail, String sourceIp) {
        persisted(new AuditEvent().setActor(truncate(actor, 100)).setAction(action).setTarget(truncate(target, 200)).setDepartmentId(department)
                .setApplicationId(app).setDetail(truncate(detail, 1000)).setSourceIp(truncate(sourceIp, 64)));
    }
    public boolean departmentExists(long id) { return count("select count(d) from Department d where d.id = :id", "id", id) > 0; }
    @Override
    public boolean applicationExists(long id) { return count("select count(a) from Application a where a.id = :id", "id", id) > 0; }
    /** Name and code of a department or application, read before deletion so the audit record stays readable. */
    public Optional<String[]> label(String table, long id) {
        String entity = switch (table) {
            case "departments" -> "Department";
            case "applications" -> "Application";
            default -> throw new IllegalArgumentException();
        };
        return query("select x.name, x.code from " + entity + " x where x.id = :id", Tuple.class, "id", id).getResultStream().findFirst()
                .map(t -> new String[] { t.get(0, String.class), t.get(1, String.class) });
    }
    /** Members, roles, permissions and administrators limited to it that keep a department from being deleted. */
    public long[] departmentUsage(long id) {
        return new long[] {
            count("select count(m) from Membership m where m.department.id = :id", "id", id),
            count("select count(a) from AdminAccount a join a.departmentIds d where d = :id", "id", id)
                + count("select count(s) from ConsoleOperatorScope s where s.departmentId = :id or :id member of s.extraDepartments", "id", id) };
    }
    /** Roles and permissions, across all departments, that keep an application from being deleted. */
    public long[] applicationUsage(long id) {
        return new long[] {
            count("select count(o) from ApplicationApi o where o.applicationId = :id", "id", id),
            count("select count(p) from ApplicationPermission p where p.applicationId = :id", "id", id) };
    }
    /** Serializes key creation and rotation of one application, so the active key limit holds under concurrency. */
    public boolean lockApplication(long id) {
        return !lockedRead(query("select a from Application a where a.id = :id", Application.class, "id", id), LockModeType.PESSIMISTIC_WRITE).isEmpty();
    }
    public boolean applicationEnabled(long id) { return count("select count(a) from Application a where a.id = :id and a.enabled = true", "id", id) > 0; }

    // ---- departments ----
    public List<Map<String,Object>> departments(Collection<Long> visible) {
        Where where = new Jpql.Where();
        if (visible != null) where.in("d.id", visible);
        List<Map<String, Object>> rows = Jpql.rows(where.bind(em.createQuery("select d.id as id, d.name as name, d.code as code, d.createdAt as createdAt from Department d"
                + where.text + " order by d.id", Tuple.class)).getResultList());
        attachCounts(rows, "memberCount", "select m.department.id, count(m) from Membership m where m.department.id in :ids group by m.department.id");
        return rows;
    }
    public long createDepartment(String name, String code) { return persisted(new Department().setName(name).setCode(code)).getId(); }
    public int updateDepartment(long id, String name, String code) {
        return update("update Department d set d.name = :name, d.code = :code where d.id = :id", "name", name, "code", code, "id", id);
    }
    public int deleteDepartment(long id) { return update("delete from Department d where d.id = :id", "id", id); }

    // ---- applications and keys ----
    public List<Map<String,Object>> applications(Collection<Long> visible) {
        Where where = new Jpql.Where();
        if (visible != null) where.in("a.id", visible);
        List<Map<String, Object>> rows = Jpql.rows(where.bind(em.createQuery("""
                select a.id as id, a.name as name, a.code as code, a.description as description, a.owner as owner, a.enabled as enabled,
                       a.rateLimit as rateLimit, a.createdAt as createdAt from Application a""" + where.text + " order by a.id", Tuple.class)).getResultList());
        attachCounts(rows, "permissionCount", "select p.applicationId, count(p) from ApplicationPermission p where p.applicationId in :ids group by p.applicationId");
        attachCounts(rows, "activeKeyCount", "select k.application.id, count(k) from ApplicationKey k where k.application.id in :ids and k.revokedAt is null "
                + "and (k.expiresAt is null or k.expiresAt > current_timestamp) group by k.application.id");
        return rows;
    }
    public long createApplication(String name, String code, String description, String owner) {
        return persisted(new Application().setName(name).setCode(code).setDescription(description).setOwner(owner).setEnabled(true)).getId();
    }
    private void protectConsole(long id) {
        if (label("applications", id).filter(row -> ConsoleIdentityUseCase.APPLICATION_CODE.equals(row[1])).isPresent()) {
            throw ApiException.conflict("内置控制台不可改码、停用或删除");
        }
    }

    public int updateApplication(long id, String name, String code, String description, String owner) {
        if (!ConsoleIdentityUseCase.APPLICATION_CODE.equals(code)) protectConsole(id);
        return update("update Application a set a.name = :name, a.code = :code, a.description = :description, a.owner = :owner where a.id = :id",
                "name", name, "code", code, "description", description, "owner", owner, "id", id);
    }
    public int applicationStatus(long id, boolean enabled) {
        if (!enabled) protectConsole(id);
        return update("update Application a set a.enabled = :enabled where a.id = :id", "enabled", enabled, "id", id);
    }
    /** Keys, webhooks, administrator grants and their rows go with it (ON DELETE CASCADE). */
    public int deleteApplication(long id) {
        protectConsole(id);
        return update("delete from Application a where a.id = :id", "id", id);
    }

    public List<Map<String,Object>> keys(long app) {
        return rows("""
                select k.id as id, k.name as name, k.keyPrefix as prefix, k.createdBy as createdBy, k.createdAt as createdAt, k.expiresAt as expiresAt,
                       k.lastUsedAt as lastUsedAt, k.revokedAt as revokedAt,
                       case when k.revokedAt is not null then 'REVOKED' when k.expiresAt is not null and k.expiresAt <= current_timestamp then 'EXPIRED'
                            else 'ACTIVE' end as status
                from ApplicationKey k where k.application.id = :app order by k.id desc""", "app", app);
    }
    private static final String ACTIVE_KEYS = "from ApplicationKey k where k.application.id = :app and k.revokedAt is null "
            + "and (k.expiresAt is null or k.expiresAt > current_timestamp)";
    public long activeKeyCount(long app) { return count("select count(k) " + ACTIVE_KEYS, "app", app); }
    /** Locking read: sees keys committed by a transaction that held the application lock before this one. */
    public long lockedActiveKeyCount(long app) {
        return lockedRead(query("select k " + ACTIVE_KEYS, ApplicationKey.class, "app", app), LockModeType.PESSIMISTIC_READ).size();
    }
    public long createKey(long app, String name, String prefix, String hash, String createdBy, Timestamp expires) {
        return persisted(new ApplicationKey().setApplication(em.getReference(Application.class, app)).setName(name).setKeyPrefix(prefix)
                .setKeyHash(hash).setCreatedBy(truncate(createdBy, 100)).setExpiresAt(Jpql.instant(expires))).getId();
    }
    public Optional<String> keyName(long app, long key) {
        return query("select k.name from ApplicationKey k where k.id = :key and k.application.id = :app", String.class, "key", key, "app", app)
                .getResultStream().findFirst();
    }
    public int revokeKey(long app, long key) {
        return update("update ApplicationKey k set k.revokedAt = current_timestamp where k.id = :key and k.application.id = :app and k.revokedAt is null",
                "key", key, "app", app);
    }
    public int revokeAllKeys(long app) {
        return update("update ApplicationKey k set k.revokedAt = current_timestamp where k.application.id = :app and k.revokedAt is null", "app", app);
    }

    // ---- users and memberships ----
    private String exact(String pattern) {
        return protection.index(pattern.substring(1, pattern.length() - 1).replace("!%", "%").replace("!_", "_").replace("!!", "!"));
    }

    private static final String USER_COLUMNS = "u.id as id, u as name, u.externalId as externalId, u.email as email, u.enabled as enabled, "
            + "u.createdAt as createdAt";
    /** Users with a membership in one of the departments. */
    private static void members(Jpql.Where where, Collection<Long> departments) {
        if (departments.isEmpty()) where.and("1=0");
        else where.and("exists (select 1 from Membership mv where mv.user.id = u.id and mv.department.id in ?)", departments);
    }
    /** visibleDepartments limits the list to members of those departments; null lists every user. */
    public Page users(String keyword, Long department, Boolean enabled, Collection<Long> visibleDepartments, int page, int size) {
        Where where = new Jpql.Where();
        if (visibleDepartments != null) members(where, visibleDepartments);
        if (enabled != null) where.and("u.enabled = ?", enabled);
        if (department != null) where.and("exists (select 1 from Membership m where m.user.id = u.id and m.department.id = ?)", department);
        if (keyword != null && !keyword.isBlank()) {
            String pattern = like(keyword.strip());
            where.and("(u.nameIndex = ? or u.externalId like ? escape '!' or u.email like ? escape '!')", exact(pattern), pattern, pattern);
        }
        return Jpql.page(em, "select " + USER_COLUMNS, "from User u", where, "u.id", page, size);
    }
    public List<Map<String,Object>> memberships(Collection<Long> users) {
        if (users.isEmpty()) return List.of();
        return rows("select m.user.id as user_id, m.department.id as department_id from Membership m where m.user.id in :users order by m.department.id",
                "users", users);
    }
    public List<Map<String,Object>> departmentUsers(long dept) {
        return rows("""
                select u.id as id, u as name, u.externalId as externalId, u.enabled as enabled
                from Membership m join m.user u where m.department.id = :dept order by u.id""", "dept", dept);
    }
    public Optional<Map<String,Object>> user(long id) {
        return Optional.ofNullable(Jpql.tuple(query("select " + USER_COLUMNS + " from User u where u.id = :id", Tuple.class, "id", id)))
                .map(Jpql::row);
    }
    public long createUser(String name, String external, String email) {
        return createUser(name, external, email, null, null);
    }
    public long createUser(String name, String external, String email, String position, String telephone) {
        return persisted(new User().setName(name).setExternalId(external).setEmail(email).setPosition(position)
                .setTelephone(telephone).setEnabled(true)).getId();
    }
    public Optional<String> lockUser(long id) {
        return lockedRead(query("select u from User u where u.id = :id", User.class, "id", id), LockModeType.PESSIMISTIC_WRITE).stream()
                .findFirst().map(User::getExternalId);
    }
    public List<Long> lockUsers(Collection<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return lockedRead(query("select u from User u where u.id in :ids order by u.id", User.class, "ids", ids), LockModeType.PESSIMISTIC_WRITE)
                .stream().map(User::getId).toList();
    }
    /** Locks the user that currently has this external id, reading past the transaction snapshot. */
    public Optional<Long> lockUserByExternal(String external) {
        return lockedRead(query("select u from User u where u.externalId = :external", User.class, "external", external), LockModeType.PESSIMISTIC_WRITE)
                .stream().findFirst().map(User::getId);
    }
    /** A missing email leaves the stored address intact. The external id is never updated here. */
    public void updateProfile(long id, String name, String email, String position, String telephone) {
        User u = em.find(User.class, id);
        u.setName(name);
        if (email != null) u.setEmail(email);
        if (position != null) u.setPosition(position);
        if (telephone != null) u.setTelephone(telephone);
        em.flush();
    }
    public void updateUser(long id, String name, String external, String email, boolean invalidate) {
        User u = em.find(User.class, id);
        u.setName(name).setExternalId(external).setEmail(email);
        if (invalidate) u.setSecurityVersion(u.getSecurityVersion() + 1);
        em.flush();
    }
    public int userStatus(long id, boolean enabled) {
        User u = em.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (u == null) return 0;
        if (!enabled) ConsoleRecovery.protectUser(em, id);
        u.setEnabled(enabled).setSecurityVersion(u.getSecurityVersion() + 1);
        em.flush();
        return 1;
    }
    public void invalidateUser(long id) {
        User u = em.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (u != null) u.setSecurityVersion(u.getSecurityVersion() + 1);
        em.flush();
    }
    /** Memberships, assignments and contexts go with the user (ON DELETE CASCADE); governance history keeps the names. */
    public int deleteUser(long id) {
        ConsoleRecovery.protectUser(em, id);
        return update("delete from User u where u.id = :id", "id", id); }
    public List<Long> userDepartments(long user) {
        return query("select m.department.id from Membership m where m.user.id = :user", Long.class, "user", user).getResultList();
    }
    /**
     * Locking reads return the latest committed rows rather than the transaction snapshot, which may predate the
     * row lock the caller just waited for. Whole-set replacements compute their difference from these.
     */
    public List<Long> lockedUserDepartments(long user) {
        return lockedRead(query("select m from Membership m where m.user.id = :user", Membership.class, "user", user), LockModeType.PESSIMISTIC_WRITE)
                .stream().map(m -> m.getId().getDepartmentId()).toList();
    }
    public void removeMembership(long user, long dept) {
        update("delete from Membership m where m.user.id = :user and m.department.id = :dept", "user", user, "dept", dept);
    }
    /** Adds the membership unless it exists; callers hold the user row, so no concurrent insert races this one. */
    public void addMembership(long user, long dept) {
        MembershipId id = new MembershipId(user, dept);
        if (em.find(Membership.class, id) != null) return;
        persisted(new Membership().setId(id).setUser(em.getReference(User.class, user)).setDepartment(em.getReference(Department.class, dept)));
    }
    public boolean member(long user, long dept) {
        return count("select count(m) from Membership m where m.user.id = :user and m.department.id = :dept", "user", user, "dept", dept) > 0;
    }
    public long members(Collection<Long> users, long dept) {
        if (users.isEmpty()) return 0;
        return count("select count(m) from Membership m where m.department.id = :dept and m.user.id in :users", "dept", dept, "users", users);
    }

    // ---- audit ----
    public Page events(AuditFilter filter, int page, int size) {
        Where where = new Jpql.Where();
        if (filter.departmentId() != null) where.and("e.departmentId = ?", filter.departmentId());
        if (filter.applicationId() != null) where.and("e.applicationId = ?", filter.applicationId());
        if (filter.visible().applications() != null) where.in("e.applicationId", filter.visible().applications());
        if (filter.visible().departments() != null) where.in("e.departmentId", filter.visible().departments());
        if (filter.actor() != null && !filter.actor().isBlank()) where.and("e.actor = ?", filter.actor().strip());
        if (filter.action() != null && !filter.action().isBlank()) where.and("e.action = ?", filter.action().strip());
        if (filter.keyword() != null && !filter.keyword().isBlank()) {
            String pattern = like(filter.keyword().strip());
            where.and("(e.target like ? escape '!' or e.detail like ? escape '!' or e.actor like ? escape '!')", pattern, pattern, pattern);
        }
        if (filter.from() != null) where.and("e.createdAt >= ?", filter.from().toInstant());
        if (filter.to() != null) where.and("e.createdAt < ?", filter.to().toInstant());
        return Jpql.page(em, """
                select e.id as id, e.actor as actor, e.action as action, e.target as target, e.detail as detail, e.sourceIp as sourceIp,
                       e.createdAt as createdAt, e.departmentId as departmentId, d.name as departmentName, e.applicationId as applicationId,
                       a.name as applicationName""", "from AuditEvent e left join e.department d left join e.application a", where, "e.id desc", page, size);
    }

    // ---- governance support ----
    public Optional<Long> userIdByExternal(String external) {
        return query("select u.id from User u where u.externalId = :external", Long.class, "external", external).getResultStream().findFirst();
    }
    public List<Map<String,Object>> departmentIdsByCodes(Collection<String> codes) {
        if (codes.isEmpty()) return List.of();
        return rows("select d.id as id, d.code as code from Department d where d.code in :codes", "codes", codes);
    }
    public int applicationRateLimit(long app, int fallback) {
        return query("select a.rateLimit from Application a where a.id = :app", Integer.class, "app", app).getResultStream()
                .filter(Objects::nonNull).findFirst().orElse(fallback);
    }
    public int setRateLimit(long app, Integer perSecond) {
        return update("update Application a set a.rateLimit = :limit where a.id = :app", "limit", perSecond, "app", app);
    }
    public Optional<Map<String,Object>> applicationRow(long app) {
        return Optional.ofNullable(Jpql.tuple(query("select a.id as id, a.name as name, a.code as code, a.enabled as enabled from Application a where a.id = :app",
                Tuple.class, "app", app))).map(Jpql::row);
    }

    // ---- console search and status ----
    public List<Map<String,Object>> searchUsers(String pattern, Collection<Long> visibleDepartments) {
        Where where = new Jpql.Where().and("(u.nameIndex = ? or u.externalId like ? escape '!' or u.email like ? escape '!')", exact(pattern), pattern, pattern);
        if (visibleDepartments != null) members(where, visibleDepartments);
        return Jpql.rows(where.bind(em.createQuery("select u.id as id, u as name, u.externalId as externalId, u.enabled as enabled from User u"
                + where.text + " order by u.id", Tuple.class)).setMaxResults(5).getResultList());
    }
    public List<Map<String,Object>> searchDepartments(String pattern, Collection<Long> visibleDepartments) {
        Where where = new Jpql.Where().and("(d.name like ? escape '!' or d.code like ? escape '!')", pattern, pattern);
        if (visibleDepartments != null) where.in("d.id", visibleDepartments);
        return Jpql.rows(where.bind(em.createQuery("select d.id as id, d.name as name, d.code as code from Department d" + where.text + " order by d.id", Tuple.class))
                .setMaxResults(5).getResultList());
    }
    public List<Map<String,Object>> searchApplications(String pattern, Collection<Long> visible) {
        Where where = new Jpql.Where().and("(a.name like ? escape '!' or a.code like ? escape '!')", pattern, pattern);
        if (visible != null) where.in("a.id", visible);
        return Jpql.rows(where.bind(em.createQuery("select a.id as id, a.name as name, a.code as code, a.enabled as enabled from Application a"
                + where.text + " order by a.id", Tuple.class)).setMaxResults(5).getResultList());
    }
    public List<Map<String,Object>> searchRoles(String pattern, Visibility visible) {
        if (visible.applications() != null || visible.departments() != null) return List.of();
        Where where = new Jpql.Where().and("(r.name like ? escape '!' or r.code like ? escape '!')", pattern, pattern);
        return Jpql.rows(where.bind(em.createQuery(
                "select r.id as id, r.name as name, r.code as code from GlobalRole r" + where.text + " order by r.id",
                Tuple.class)).setMaxResults(5).getResultList());
    }
    public Map<String,Object> consoleCounts() {
        LinkedHashMap<String, Object> result = new LinkedHashMap<String,Object>();
        result.put("users", count("select count(u) from User u"));
        result.put("enabledUsers", count("select count(u) from User u where u.enabled = true"));
        result.put("departments", count("select count(d) from Department d"));
        result.put("applications", count("select count(a) from Application a"));
        result.put("enabledApplications", count("select count(a) from Application a where a.enabled = true"));
        result.put("roles", count("select count(r) from GlobalRole r"));
        result.put("permissions", count("select count(p) from ApplicationPermission p"));
        result.put("assignments", count("select count(ur) from GlobalRoleGrant ur where ur.expiresAt is null or ur.expiresAt > current_timestamp"));
        result.put("activeSessions", count("select count(c) from IdentitySession c where c.revokedAt is null and c.expiresAt > current_timestamp"));
        return result;
    }

    /** 查询完整实体，触发解密与 PostLoad 验签。 */
    public Optional<String> telephone(long id) {
        return Optional.ofNullable(em.find(com.melonhub.rbac.entity.User.class, id))
                .map(com.melonhub.rbac.entity.User::getTelephone);
    }

    /** 到期清理由全局授予驱动。加锁后装载实体，触发签名校验。 */
    public List<Map<String, Object>> lapsedAssignments(int limit) {
        return query("select g from GlobalRoleGrant g where g.expiresAt <= current_timestamp order by g.id",
                com.melonhub.rbac.entity.GlobalRoleGrant.class).setMaxResults(limit)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList().stream()
                .map(g -> Map.<String, Object>of("userId", g.userId(), "roleId", g.roleId())).toList();
    }

    public int deleteLapsedAssignment(long user, long role) {
        return update("delete from GlobalRoleGrant g where g.userId=:user and g.roleId=:role and g.expiresAt <= current_timestamp",
                "user", user, "role", role);
    }

    public long expiringCount(Timestamp deadline) {
        return count("select count(g) from GlobalRoleGrant g where g.expiresAt > current_timestamp and g.expiresAt <= :deadline",
                "deadline", deadline.toInstant());
    }

    public long pendingCount(Visibility visible) {
        return openCount(visible, com.melonhub.rbac.service.port.authorization.GovernanceKind.REQUEST);
    }

    public long openReviewCount(Visibility visible) {
        return openCount(visible, com.melonhub.rbac.service.port.authorization.GovernanceKind.REVIEW);
    }

    private long openCount(Visibility visible, com.melonhub.rbac.service.port.authorization.GovernanceKind kind) {
        if (visible.departments() != null || visible.applications() != null) return 0;
        return count("select count(g) from GlobalRoleGovernance g where g.kind=:kind and g.openSlot=true", "kind", kind);
    }
}
