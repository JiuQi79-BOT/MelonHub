package com.melonhub.rbac.dao;

import com.melonhub.rbac.service.port.identity.CourseAuditStore;

import com.melonhub.rbac.service.port.identity.IdentityDirectoryStore;

import com.melonhub.rbac.service.port.identity.IdentitySessionStore;

import com.melonhub.rbac.entity.IdentityCredential;
import com.melonhub.rbac.entity.IdentitySession;
import com.melonhub.rbac.entity.AuditEvent;
import com.melonhub.rbac.entity.AuditSeal;
import com.melonhub.rbac.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 统一身份接口所需的用户、组织、权限和令牌索引查询。
 */
@Repository
@Transactional
public class IdentityDao implements IdentitySessionStore, IdentityDirectoryStore, CourseAuditStore {
    @org.springframework.beans.factory.annotation.Autowired
    private com.melonhub.rbac.security.integrity.RecordProtection protection;


    private static final List<String> COURSE_AUDIT_TYPES =
            List.of("score_changed", "group_changed", "milestone_changed", "roster_changed");

    private final EntityManager entityManager;

    /**
     * 创建统一身份 DAO。
     *
     * @param entityManager JPA 实体管理器
     */
    public IdentityDao(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * 按登录名读取启用凭据。
     *
     * @param username 登录名
     * @return 凭据
     */
    public Optional<CredentialRow> credential(String username) {
        List<Tuple> rows = entityManager.createQuery(
                        "select u as signedUser, c.userId as userId, c.username as username, c.passwordHash as passwordHash, "
                                + "c.mfaSecret as mfaSecret, c.mfaPendingSecret as mfaPendingSecret, c.mfaLastStep as mfaLastStep "
                                + "from IdentityCredential c join c.user u "
                                + "where c.username = :username and c.enabled = true and u.enabled = true",
                        Tuple.class
                )
                .setParameter("username", username)
                .setMaxResults(1)
                .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Tuple row = rows.get(0);
        return Optional.of(new CredentialRow(
                row.get("userId", Long.class),
                row.get("username", String.class),
                row.get("passwordHash", String.class),
                row.get("mfaSecret", String.class),
                row.get("mfaPendingSecret", String.class),
                row.get("mfaLastStep", Long.class)
        ));
    }

    /**
     * 按统一身份用户标识查询用户。
     *
     * @param externalId 统一身份用户标识
     * @return 用户
     */
    public Optional<UserRow> userByExternalId(String externalId) {
        List<Tuple> rows = entityManager.createQuery(
                        "select u.id as id, u.externalId as externalId, u as name from User u "
                                + "where u.externalId = :externalId and u.enabled = true",
                        Tuple.class
                )
                .setParameter("externalId", externalId)
                .setMaxResults(1)
                .getResultList();
        return rows.stream().findFirst().map(IdentityDao::userRow);
    }

    public List<UserRow> lockEnabledUsersByExternalIds(Collection<String> externalIds) {
        if (externalIds.isEmpty()) return List.of();
        return entityManager.createQuery("select u from User u where u.externalId in :externalIds and u.enabled = true order by u.id", User.class)
                .setParameter("externalIds", externalIds).setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
                .getResultList().stream().map(user -> new UserRow(user.getId(), user.getExternalId(), user.getName())).toList();
    }

    /** 返回用户唯一组织部门，多部门用户必须由调用契约明确给出归属。 */
    public Optional<Long> singleMembershipDepartment(long userId) {
        List<Long> departments = entityManager.createQuery(
                        "select m.id.departmentId from Membership m where m.user.id = :userId order by m.id.departmentId", Long.class)
                .setParameter("userId", userId)
                .setMaxResults(2)
                .getResultList();
        return departments.size() == 1 ? Optional.of(departments.get(0)) : Optional.empty();
    }

    /** 验证身份用户是否属于明确指定的组织部门。 */
    public boolean userBelongsToDepartment(long userId, long departmentId) {
        return entityManager.createQuery("select count(m) from Membership m where m.user.id = :userId and m.id.departmentId = :departmentId", Long.class)
                .setParameter("userId", userId)
                .setParameter("departmentId", departmentId)
                .getSingleResult() > 0;
    }

    /**
     * 按数据库用户主键查询用户。
     *
     * @param userId 用户主键
     * @return 用户
     */
    public Optional<UserRow> userById(long userId) {
        List<Tuple> rows = entityManager.createQuery(
                        "select u.id as id, u.externalId as externalId, u as name from User u "
                                + "where u.id = :userId and u.enabled = true",
                        Tuple.class
                )
                .setParameter("userId", userId)
                .setMaxResults(1)
                .getResultList();
        return rows.stream().findFirst().map(IdentityDao::userRow);
    }

    public Optional<UserRow> sessionUser(String tokenHash, String audience, Instant now) {
        return entityManager.createQuery("""
                        select u.id as id, u.externalId as externalId, u as name
                        from IdentitySession s join s.user u
                        where s.tokenHash = :tokenHash and s.audience = :audience and u.enabled = true
                          and s.revokedAt is null and s.expiresAt > :now""", Tuple.class)
                .setParameter("tokenHash", tokenHash).setParameter("audience", audience).setParameter("now", now)
                .getResultStream().findFirst().map(IdentityDao::userRow);
    }

    /**
     * 读取用户在指定软件中的有效角色编码。
     *
     * @param userId 用户主键
     * @param applicationCode 软件编码
     * @return 角色编码
     */
    public List<String> roles(long userId, String applicationCode) {
        List<Long> roles = effectiveRoleIds(userId, applicationCode);
        if (roles.isEmpty()) return List.of();
        return entityManager.createQuery("select distinct r.code from Role r where r.id in :roles and r.enabled = true order by r.code", String.class)
                .setParameter("roles", roles).getResultList();
    }

    /**
     * 读取用户在指定软件中的有效权限编码。
     *
     * @param userId 用户主键
     * @param applicationCode 软件编码
     * @return 权限编码
     */
    public List<String> permissions(long userId, String applicationCode) {
        List<Long> roles = effectiveRoleIds(userId, applicationCode);
        if (roles.isEmpty()) return List.of();
        return entityManager.createQuery("""
select p.code, rp from RolePermission rp join rp.permission p join rp.role r
                where rp.role.id in :roles and r.enabled = true order by p.code""", Tuple.class)
                .setParameter("roles", roles).getResultList()
                .stream().map(row -> row.get(0, String.class)).distinct().toList();
    }

    /** 读取有效查看权限所在的部门，避免把单部门授权用于整个软件。 */
    public List<Long> permissionDepartments(long userId, String applicationCode, String permission) {
        List<Long> roles = effectiveRoleIds(userId, applicationCode);
        if (roles.isEmpty()) return List.of();
        return entityManager.createQuery("""
select p.department.id, rp from RolePermission rp join rp.permission p join rp.role r
                where r.id in :roles and r.enabled = true and p.code = :permission order by p.department.id""", Tuple.class)
                .setParameter("roles", roles)
                .setParameter("permission", permission).getResultList()
                .stream().map(row -> row.get(0, Long.class)).distinct().toList();
    }

    private List<Long> effectiveRoleIds(long userId, String applicationCode) {
        List<Tuple> direct = entityManager.createQuery("""
select ur.role.id, ur.departmentId, ur.application.id, ur from UserRole ur join ur.role r join r.application a
                where ur.user.id = :user and a.code = :app and a.enabled = true and r.enabled = true
                and (ur.expiresAt is null or ur.expiresAt > current_timestamp)""", Tuple.class)
                .setParameter("user", userId).setParameter("app", applicationCode).getResultList();
        LinkedHashSet<Long> result = new LinkedHashSet<Long>();
        for (Tuple row : direct) {
            long root = row.get(0, Long.class), dept = row.get(1, Long.class), app = row.get(2, Long.class);
            HashMap<Long, List<Long>> parents = new HashMap<Long, List<Long>>();
            for (Tuple edge : entityManager.createQuery("""
select ri.id.childRoleId, ri.id.parentRoleId from RoleInheritance ri
                    where ri.childRole.department.id = :dept and ri.childRole.application.id = :app""", Tuple.class)
                    .setParameter("dept", dept).setParameter("app", app).getResultList())
                parents.computeIfAbsent(edge.get(0, Long.class), k -> new ArrayList<>()).add(edge.get(1, Long.class));
            ArrayList<Long> pending = new ArrayList<Long>(); pending.add(root);
            while (!pending.isEmpty()) {
                long role = pending.remove(pending.size() - 1);
                if (!result.add(role)) continue;
                pending.addAll(parents.getOrDefault(role, List.of()));
            }
        }
        return new ArrayList<>(result);
    }

    /** 在授权部门内查询课程业务事件及操作人的资料。 */
    public CourseAuditStore.AuditPage courseAuditEvents(String applicationCode, List<Long> departments, String actor, Long actorId,
                                        String target, Instant from, Instant to, int page, int pageSize) {
        Jpql.Where where = new Jpql.Where()
                .and("a.code = ?", applicationCode)
                .in("e.departmentId", departments)
                .and("(e.identityType in ? or (e.identityType is null and e.action in ?))",
                        COURSE_AUDIT_TYPES, COURSE_AUDIT_TYPES);
        if (actor != null && !actor.isBlank()) {
            String pattern = Jpql.like(actor.strip());
            where.and("(e.actor like ? escape '!' or u.nameIndex = ?)", pattern, protection.index(actor.strip()));
        }
        if (actorId != null) where.and("u.id = ?", actorId);
        if (target != null && !target.isBlank()) where.and("e.target like ? escape '!'", Jpql.like(target.strip()));
        if (from != null) where.and("e.createdAt >= ?", from);
        if (to != null) where.and("e.createdAt <= ?", to);
        RbacDao.Page result = Jpql.page(entityManager, """
                select e.id as id, e.createdAt as at, coalesce(e.identityType, e.action) as type, e.target as target, e.actor as actorNo,
                       u.id as actorId, u as actorName, e.identityObjectType as objectType,
                       e.identityObjectId as objectId, e.detail as detail
                """, "from AuditEvent e join e.application a left join User u on u.externalId = e.actor",
                where, "e.createdAt desc, e.id desc", page, pageSize);
        return new CourseAuditStore.AuditPage(result.items(), result.total());
    }

    /** 批量读取当前角色，限制在查询者有权查看的部门。 */
    public Map<Long, List<String>> auditActorRoles(Collection<Long> userIds, String applicationCode, List<Long> departments) {
        if (userIds.isEmpty()) return Map.of();
        Map<Long, List<String>> result = new HashMap<>();
        List<Tuple> rows = entityManager.createQuery("""
                select distinct ur.user.id as userId, r.code as code, ur as verifiedRelation from UserRole ur join ur.role r join r.application a
                where ur.user.id in :userIds and a.code = :applicationCode and a.enabled = true and r.enabled = true
                  and ur.departmentId in :departments and (ur.expiresAt is null or ur.expiresAt > current_timestamp)
                order by r.code
                """, Tuple.class)
                .setParameter("userIds", userIds)
                .setParameter("applicationCode", applicationCode)
                .setParameter("departments", departments)
                .getResultList();
        for (Tuple row : rows) {
            result.computeIfAbsent(row.get("userId", Long.class), ignored -> new ArrayList<>())
                    .add(row.get("code", String.class).toLowerCase(Locale.ROOT));
        }
        return result;
    }

    /**
     * 分页读取部门。
     *
     * @param keyword 部门名称或编码关键字
     * @param parentId 父部门
     * @param page 页码
     * @param pageSize 页大小
     * @return 部门行
     */
    public List<DepartmentRow> departments(String keyword, Long parentId, int page, int pageSize) {
        StringBuilder jpql = new StringBuilder(
                "select d.id as id, d.code as code, d.name as name, d.parent.id as parentId "
                        + "from Department d where 1 = 1"
        );
        if (parentId == null) {
            jpql.append(" and d.parent is null");
        } else {
            jpql.append(" and d.parent.id = :parentId");
        }
        if (keyword != null && !keyword.isBlank()) {
            jpql.append(" and (d.name like :keyword or d.code like :keyword)");
        }
        jpql.append(" order by d.id");
        jakarta.persistence.TypedQuery<Tuple> query = entityManager.createQuery(jpql.toString(), Tuple.class);
        if (parentId != null) {
            query.setParameter("parentId", parentId);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.setParameter("keyword", "%" + keyword.strip() + "%");
        }
        List<Tuple> rows = query.setFirstResult((int) Math.min(Integer.MAX_VALUE, (long) (page - 1) * pageSize))
                .setMaxResults(pageSize).getResultList();
        Set<Long> departmentIds = new LinkedHashSet<>();
        for (Tuple row : rows) {
            departmentIds.add(row.get("id", Long.class));
        }
        Set<Long> parents = new LinkedHashSet<>();
        if (!departmentIds.isEmpty()) {
            parents.addAll(entityManager.createQuery(
                            "select distinct d.parent.id from Department d where d.parent.id in :ids",
                            Long.class
                    )
                    .setParameter("ids", departmentIds)
                    .getResultList());
        }
        return rows.stream().map(row -> new DepartmentRow(
                row.get("id", Long.class),
                row.get("code", String.class),
                row.get("name", String.class),
                row.get("parentId", Long.class),
                parents.contains(row.get("id", Long.class))
        )).toList();
    }

    /**
     * 统计部门数量。
     *
     * @param keyword 部门名称或编码关键字
     * @param parentId 父部门
     * @return 数量
     */
    public long departmentCount(String keyword, Long parentId) {
        StringBuilder jpql = new StringBuilder("select count(d) from Department d where 1 = 1");
        if (parentId == null) {
            jpql.append(" and d.parent is null");
        } else {
            jpql.append(" and d.parent.id = :parentId");
        }
        if (keyword != null && !keyword.isBlank()) {
            jpql.append(" and (d.name like :keyword or d.code like :keyword)");
        }
        jakarta.persistence.TypedQuery<Long> query = entityManager.createQuery(jpql.toString(), Long.class);
        if (parentId != null) {
            query.setParameter("parentId", parentId);
        }
        if (keyword != null && !keyword.isBlank()) {
            query.setParameter("keyword", "%" + keyword.strip() + "%");
        }
        return query.getSingleResult();
    }

    /**
     * 查询部门是否存在。
     *
     * @param departmentId 部门主键
     * @return 是否存在
     */
    public boolean departmentExists(long departmentId) {
        return entityManager.createQuery("select count(d) from Department d where d.id = :id", Long.class)
                .setParameter("id", departmentId)
                .getSingleResult() > 0;
    }

    public boolean departmentsExist(Set<Long> departmentIds) {
        if (departmentIds.isEmpty()) return true;
        return entityManager.createQuery("select count(d) from Department d where d.id in :ids", Long.class)
                .setParameter("ids", departmentIds).getSingleResult() == departmentIds.size();
    }

    /**
     * 分页查询部门成员。
     *
     * @param departmentId 部门主键
     * @param keyword 用户标识或姓名关键字
     * @param page 页码
     * @param pageSize 页大小
     * @return 部门用户
     */
    public List<DepartmentUserRow> departmentUsers(long departmentId, String keyword, int page, int pageSize) {
        StringBuilder jpql = new StringBuilder(
                "select u.externalId as userId, u.externalId as no, u as name, d.id as departmentId, d.name as departmentName "
                        + "from Membership m join m.user u join m.department d where d.id = :departmentId and u.enabled = true"
        );
        if (keyword != null && !keyword.isBlank()) {
            jpql.append(" and (u.externalId like :keyword or u.nameIndex = :exact)");
        }
        jpql.append(" order by u.id");
        jakarta.persistence.TypedQuery<Tuple> query = entityManager.createQuery(jpql.toString(), Tuple.class)
                .setParameter("departmentId", departmentId);
        if (keyword != null && !keyword.isBlank()) {
            query.setParameter("exact", protection.index(keyword)).setParameter("keyword", "%" + keyword.strip() + "%");
        }
        return query.setFirstResult((int) Math.min(Integer.MAX_VALUE, (long) (page - 1) * pageSize))
                .setMaxResults(pageSize).getResultList().stream()
                .map(row -> new DepartmentUserRow(
                        row.get("userId", String.class),
                        row.get("no", String.class),
                        row.get("name", User.class).getName(),
                        row.get("departmentId", Long.class),
                        row.get("departmentName", String.class)
                ))
                .toList();
    }

    /**
     * 统计部门成员数量。
     *
     * @param departmentId 部门主键
     * @param keyword 用户标识或姓名关键字
     * @return 数量
     */
    public long departmentUserCount(long departmentId, String keyword) {
        StringBuilder jpql = new StringBuilder(
                "select count(m) from Membership m join m.user u where m.department.id = :departmentId and u.enabled = true"
        );
        if (keyword != null && !keyword.isBlank()) {
            jpql.append(" and (u.externalId like :keyword or u.nameIndex = :exact)");
        }
        jakarta.persistence.TypedQuery<Long> query = entityManager.createQuery(jpql.toString(), Long.class)
                .setParameter("departmentId", departmentId);
        if (keyword != null && !keyword.isBlank()) {
            query.setParameter("exact", protection.index(keyword)).setParameter("keyword", "%" + keyword.strip() + "%");
        }
        return query.getSingleResult();
    }

    /**
     * 保存或更新登录凭据。
     *
     * @param userId 用户主键
     * @param username 登录名
     * @param passwordHash BCrypt 摘要
     */
    public void upsertCredential(long userId, String username, String passwordHash) {
        IdentityCredential credential = entityManager.find(IdentityCredential.class, userId);
        if (credential == null) {
            entityManager.persist(new IdentityCredential(userId, username, passwordHash, true));
        } else {
            credential.setUsername(username).setPasswordHash(passwordHash).setEnabled(true);
        }
        entityManager.flush();
    }

    /** 外部标识变化后，统一身份登录名跟随用户资料。 */
    public void renameCredential(long userId, String username) {
        entityManager.createQuery("update IdentityCredential c set c.username = :username where c.userId = :userId")
                .setParameter("username", username)
                .setParameter("userId", userId)
                .executeUpdate();
        entityManager.clear();
    }

    /** 在用户写锁内撤销统一身份会话。 */
    public void revokeUserSessions(long userId) {
        entityManager.createQuery("update IdentitySession s set s.revokedAt = :now "
                        + "where s.user.id = :userId and s.revokedAt is null")
                .setParameter("now", Instant.now())
                .setParameter("userId", userId)
                .executeUpdate();
        entityManager.clear();
    }

    /**
     * 建立 JWT 会话索引。
     *
     * @param tokenHash JWT 摘要
     * @param verified 已校验的凭据
     * @param audience 目标系统
     * @param expiresAt 过期时间
     */
    public boolean createSession(String tokenHash, CredentialRow verified, String audience, Instant expiresAt) {
        // 与改密、停用和改名使用相同的用户行锁，防止并发登录用旧凭据建立会话。
        User user = entityManager.find(User.class, verified.userId(), jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        if (user == null || !user.isEnabled() || !user.getExternalId().equals(verified.username())) return false;
        IdentityCredential current = entityManager.find(IdentityCredential.class, verified.userId(),
                jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        if (current == null || !current.isEnabled() || !current.getUsername().equals(verified.username())
                || !current.getPasswordHash().equals(verified.passwordHash())) return false;
        entityManager.persist(new IdentitySession(tokenHash, user, audience, expiresAt));
        entityManager.flush();
        return true;
    }

    /**
     * 判断 JWT 会话是否仍然有效。
     *
     * @param tokenHash JWT 摘要
     * @param now 当前时间
     * @return 是否有效
     */
    public boolean activeSession(String tokenHash, Instant now) {
        return entityManager.createQuery(
                        "select count(s) from IdentitySession s where s.tokenHash = :tokenHash "
                                + "and s.revokedAt is null and s.expiresAt > :now and s.user.enabled = true",
                        Long.class
                )
                .setParameter("tokenHash", tokenHash)
                .setParameter("now", now)
                .getSingleResult() > 0;
    }

    /** 在用户和凭据行锁下替换密码，并撤销该用户的所有应用会话。 */
    public boolean replaceCredentialPassword(long userId, String expectedHash, String newHash, Instant revokedAt) {
        User user = entityManager.find(User.class, userId, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (user == null || !user.isEnabled()) return false;
        IdentityCredential credential = entityManager.find(IdentityCredential.class, userId,
                jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (credential == null || !credential.isEnabled() || !credential.getPasswordHash().equals(expectedHash)) return false;
        credential.setPasswordHash(newHash);
        entityManager.flush();
        entityManager.createQuery("update IdentitySession s set s.revokedAt = :revokedAt "
                        + "where s.user.id = :userId and s.revokedAt is null")
                .setParameter("revokedAt", revokedAt)
                .setParameter("userId", userId)
                .executeUpdate();
        entityManager.clear();
        return true;
    }

    /** 保存待绑定的身份 TOTP 密钥；已经绑定时拒绝覆盖。 */
    public boolean setIdentityMfaPending(long userId, String secret) {
        IdentityCredential credential = lockIdentityCredential(userId);
        if (credential == null || credential.getMfaSecret() != null) return false;
        credential.setMfaPendingSecret(secret);
        return true;
    }

    /** 验证绑定仍指向本次待确认密钥后启用 TOTP，并结束现有会话。 */
    public boolean confirmIdentityMfa(long userId, String pendingSecret, long step, Instant revokedAt) {
        IdentityCredential credential = lockIdentityCredential(userId);
        if (credential == null || credential.getMfaSecret() != null
                || !pendingSecret.equals(credential.getMfaPendingSecret())) return false;
        credential.setMfaSecret(pendingSecret).setMfaPendingSecret(null).setMfaLastStep(step);
        revokeIdentitySessions(userId, revokedAt);
        return true;
    }

    /** 原子地消费一个未使用的 TOTP 时间步，防止同一口令并发复用。 */
    public boolean consumeIdentityMfaStep(long userId, String expectedHash, String secret, long step) {
        IdentityCredential credential = lockIdentityCredential(userId);
        if (credential == null || !credential.getPasswordHash().equals(expectedHash)
                || !secret.equals(credential.getMfaSecret()) || step <= credential.getMfaLastStep()) return false;
        credential.setMfaLastStep(step);
        return true;
    }

    /** 验证密码摘要、密钥和时间步后关闭身份 TOTP，并撤销所有受众会话。 */
    public boolean disableIdentityMfa(long userId, String expectedHash, String secret, long step, Instant revokedAt) {
        IdentityCredential credential = lockIdentityCredential(userId);
        if (credential == null || !credential.getPasswordHash().equals(expectedHash)
                || !secret.equals(credential.getMfaSecret()) || step <= credential.getMfaLastStep()) return false;
        credential.setMfaSecret(null).setMfaPendingSecret(null).setMfaLastStep(step);
        revokeIdentitySessions(userId, revokedAt);
        return true;
    }

    private IdentityCredential lockIdentityCredential(long userId) {
        entityManager.find(User.class, userId, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        IdentityCredential credential = entityManager.find(IdentityCredential.class, userId);
        if (credential == null || !credential.isEnabled()) return null;
        entityManager.refresh(credential, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        return credential;
    }

    private void revokeIdentitySessions(long userId, Instant revokedAt) {
        entityManager.flush();
        entityManager.createQuery("update IdentitySession s set s.revokedAt = :revokedAt "
                        + "where s.user.id = :userId and s.revokedAt is null")
                .setParameter("revokedAt", revokedAt)
                .setParameter("userId", userId)
                .executeUpdate();
        entityManager.clear();
    }

    public Event recordCourseAudit(long userId, long applicationId, Long departmentId, String requestId, String type,
                                   String objectType, String objectId, String target, String before, String after) {
        entityManager.find(AuditSeal.class, 1, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        AuditEvent existing = entityManager.createQuery("select e from AuditEvent e where e.applicationId = :applicationId and e.requestId = :requestId", AuditEvent.class)
                .setParameter("applicationId", applicationId)
                .setParameter("requestId", requestId).getResultStream().findFirst().orElse(null);
        String action = "COURSE_AUDIT_" + type.toUpperCase(Locale.ROOT);
        String detail = "objectType=" + objectType + "; objectId=" + objectId
                + "; before=" + before + "; after=" + after;
        if (existing != null) {
            return courseAuditEvent(existing);
        }
        User user = entityManager.find(User.class, userId, jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        if (user == null || !user.isEnabled()) return null;
        AuditEvent event = new AuditEvent().setActor(user.getExternalId()).setAction(action).setTarget(target)
                .setDepartmentId(departmentId).setApplicationId(applicationId).setSourceIp("").setDetail(detail)
                .setIdentityAudit(requestId, type, objectType, objectId);
        entityManager.persist(event);
        entityManager.flush();
        return courseAuditEvent(event);
    }

    private static Event courseAuditEvent(AuditEvent event) {
        return new Event(event.getId(), event.getCreatedAt(), event.getActor(), event.getDepartmentId(),
                event.getIdentityType(), event.getIdentityObjectType(), event.getIdentityObjectId(), event.getTarget(), event.getDetail());
    }

    /**
     * 撤销 JWT 会话。
     *
     * @param tokenHash JWT 摘要
     * @param revokedAt 撤销时间
     */
    public void revokeSession(String tokenHash, Instant revokedAt) {
        entityManager.createQuery(
                        "update IdentitySession s set s.revokedAt = :revokedAt "
                                + "where s.tokenHash = :tokenHash and s.revokedAt is null"
                )
                .setParameter("revokedAt", revokedAt)
                .setParameter("tokenHash", tokenHash)
                .executeUpdate();
        entityManager.clear();
    }

    private static UserRow userRow(Tuple row) {
        return new UserRow(row.get("id", Long.class), row.get("externalId", String.class), row.get("name", User.class).getName());
    }
}
