package com.melonhub.rbac.service.structured.rbac;

import java.util.HashMap;
import com.melonhub.rbac.dao.RbacDao.AuditFilter;

import com.melonhub.rbac.service.port.constraint.*;

import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dao.IdentityDao;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.security.ClientAddress;
import com.melonhub.rbac.security.Credentials;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredRbacService implements RbacUseCase {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_ACTIVE_KEYS = 10;

    private final RbacDao dao;

    private final PermissionCache cache;
    private final WebhookUseCase webhooks;

    private final IdentityDao identity;

    public StructuredRbacService(RbacDao dao,
            PermissionCache cache,
            WebhookUseCase webhooks,
            IdentityDao identity) {
        this.dao = dao; this.cache = cache; this.webhooks = webhooks; this.identity = identity;
    }

    public Map<String,Object> health() {
        boolean database;
        try { database = dao.healthy(); } catch (RuntimeException e) { database = false; }
        LinkedHashMap<String, Object> result = new LinkedHashMap<String,Object>();
        result.put("status", database ? "UP" : "DOWN");
        result.put("database", database ? "UP" : "DOWN");
        result.put("storage", "mysql");
        result.put("cache", cache.health());
        result.put("model", "RBAC2");
        return result;
    }

    public void audit(String actor, String action, String target, Long department, Long app) { audit(actor, action, target, department, app, ""); }
    public void audit(String actor, String action, String target, Long department, Long app, String detail) {
        dao.audit(actor, action, target, department, app, detail, ClientAddress.current());
    }

    private static Map<String,Object> page(RbacDao.Page page, int number, int size) {
        return RbacUseCase.page(page.items(), page.total(), number, size);
    }

    // ---- departments ----
    /** visible limits the list to those departments; null lists them all. */
    public List<Map<String,Object>> departments(Collection<Long> visible) { return dao.departments(visible); }
    @Transactional public long department(Requests.Department body, Long id, String actor) {
        if (id == null) {
            id = dao.createDepartment(body.name(), body.code());
            audit(actor, "DEPARTMENT_CREATED", body.name(), id, null, "编码 " + body.code());
        } else {
            if (dao.updateDepartment(id, body.name(), body.code()) == 0) throw ApiException.missing("部门不存在");
            audit(actor, "DEPARTMENT_UPDATED", body.name(), id, null, "编码 " + body.code());
        }
        return id;
    }
    @Transactional public void deleteDepartment(long id, String actor) {
        String[] label = dao.label("departments", id).orElseThrow(() -> ApiException.missing("部门不存在"));
        long[] used = dao.departmentUsage(id);
        String left = remaining(used[0], "名成员", used[1], "名限定于该部门的管理员");
        if (!left.isEmpty()) throw ApiException.conflict("部门下还有 " + left + "，请先移除后再删除");
        dao.deleteDepartment(id);
        audit(actor, "DEPARTMENT_DELETED", label[0], null, null, "编码 " + label[1]);
    }
    private static String remaining(Object... countUnitPairs) {
        ArrayList<String> parts = new ArrayList<String>();
        for (int i = 0; i < countUnitPairs.length; i += 2) {
            long n = (Long) countUnitPairs[i];
            if (n > 0) parts.add(n + " " + countUnitPairs[i + 1]);
        }
        return String.join("、", parts);
    }

    // ---- applications and keys ----
    public List<Map<String,Object>> applications(Collection<Long> visible) { return dao.applications(visible); }
    @Transactional public Map<String,Object> application(Requests.Application body, String actor) {
        long id = dao.createApplication(body.name(), body.code(), text(body.description()), text(body.owner()));
        Map<String, Object> key = newKey(id, "默认密钥", null, actor);
        audit(actor, "APPLICATION_CREATED", body.name(), null, id, "编码 " + body.code() + "，已生成默认密钥 " + key.get("prefix"));
        LinkedHashMap<String, Object> result = new LinkedHashMap<String,Object>();
        result.put("id", id);
        result.put("apiKey", key.get("apiKey"));
        result.put("keyId", key.get("id"));
        return result;
    }
    @Transactional public long updateApplication(long id, Requests.Application body, String actor) {
        if (dao.updateApplication(id, body.name(), body.code(), text(body.description()), text(body.owner())) == 0) throw ApiException.missing("软件不存在");
        audit(actor, "APPLICATION_UPDATED", body.name(), null, id, "编码 " + body.code());
        return id;
    }
    @Transactional public void applicationStatus(long id, boolean enabled, String actor) {
        if (dao.applicationStatus(id, enabled) == 0) throw ApiException.missing("软件不存在");
        cache.touchApplication(id);
        webhooks.emit(id, enabled ? "application.enabled" : "application.disabled", Map.of());
        audit(actor, enabled ? "APPLICATION_ENABLED" : "APPLICATION_DISABLED", "application:" + id, null, id, enabled ? "" : "已停用软件访问");
    }
    @Transactional public void deleteApplication(long id, String actor) {
        String[] label = dao.label("applications", id).orElseThrow(() -> ApiException.missing("软件不存在"));
        long[] used = dao.applicationUsage(id);
        String left = remaining(used[0], "个 API", used[1], "个权限");
        if (!left.isEmpty()) throw ApiException.conflict("软件下还有 " + left + "，请先删除，或改为停用");
        cache.touchApplication(id);
        dao.deleteApplication(id);
        audit(actor, "APPLICATION_DELETED", label[0], null, id, "编码 " + label[1]);
    }
    public List<Map<String,Object>> keys(long app) {
        if (!dao.applicationExists(app)) throw ApiException.missing("软件不存在");
        return dao.keys(app);
    }
    @Transactional public Map<String,Object> createKey(long app, Requests.ApiKey body, String actor) {
        if (!dao.lockApplication(app)) throw ApiException.missing("软件不存在");
        if (dao.lockedActiveKeyCount(app) >= MAX_ACTIVE_KEYS) throw ApiException.conflict("每个软件最多保留 " + MAX_ACTIVE_KEYS + " 个有效密钥，请先吊销不用的密钥");
        Map<String, Object> key = newKey(app, body.name().strip(), body.expiresInDays(), actor);
        audit(actor, "API_KEY_CREATED", body.name(), null, app,
                key.get("prefix") + (body.expiresInDays() == null ? "，永不过期" : "，" + body.expiresInDays() + " 天后过期"));
        return key;
    }
    @Transactional public void revokeKey(long app, long key, String actor) {
        String name = dao.keyName(app, key).orElseThrow(() -> ApiException.missing("密钥不存在"));
        if (dao.revokeKey(app, key) == 0) throw ApiException.conflict("密钥已被吊销");
        cache.touchKeys(app);
        webhooks.emit(app, "apikey.revoked", Map.of("keyId", key, "name", name));
        audit(actor, "API_KEY_REVOKED", name, null, app, "key:" + key);
    }
    /** Emergency rotation: every existing key stops working at once. Prefer create + revoke for planned rotation. */
    @Transactional public String rotateKey(long app, String actor) {
        if (!dao.lockApplication(app)) throw ApiException.missing("软件不存在");
        int revoked = dao.revokeAllKeys(app);
        Map<String, Object> key = newKey(app, "轮换密钥 " + LocalDate.now(ZONE), null, actor);
        cache.touchKeys(app);
        webhooks.emit(app, "apikey.revoked", Map.of("rotated", true, "revoked", revoked));
        audit(actor, "API_KEY_ROTATED", "application:" + app, null, app, "吊销 " + revoked + " 个旧密钥，新密钥 " + key.get("prefix"));
        return (String) key.get("apiKey");
    }
    private Map<String,Object> newKey(long app, String name, Integer days, String actor) {
        String key = Credentials.apiKey();
        Instant expires = days == null ? null : Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(days, ChronoUnit.DAYS);
        long id = dao.createKey(app, name, Credentials.prefix(key), Credentials.hash(key), actor, expires == null ? null : Timestamp.from(expires));
        LinkedHashMap<String, Object> result = new LinkedHashMap<String,Object>();
        result.put("id", id);
        result.put("name", name);
        result.put("prefix", Credentials.prefix(key));
        result.put("apiKey", key);
        result.put("expiresAt", expires);
        return result;
    }

    // ---- users ----
    @Transactional(readOnly=true) public Map<String,Object> users(String keyword, Long department, Boolean enabled, Collection<Long> visibleDepartments,
                                                                 int page, int size) {
        com.melonhub.rbac.dao.RbacDao.Page result = dao.users(keyword, department, enabled, visibleDepartments, page, size);
        attach(result.items(), dao.memberships(ids(result.items())), "user_id", "department_id", "departmentIds");
        return page(result, page, size);
    }
    public List<Map<String,Object>> departmentUsers(long dept) {
        if (!dao.departmentExists(dept)) throw ApiException.missing("部门不存在");
        return dao.departmentUsers(dept);
    }
    @Transactional public long user(Requests.User body, Long id, String actor) { return user(body, id, actor, null); }
    /**
     * Creates or changes a user. An operator limited to some departments (scope) only places new users in them;
     * a user who also belongs to other departments keeps their profile and those memberships, so the operator can
     * only add or remove memberships within its own departments.
     */
    @Transactional public long user(Requests.User body, Long id, String actor, Collection<Long> scope) {
        LinkedHashSet<Long> departments = new LinkedHashSet<>(body.departmentIds());
        if (scope != null && id == null && (departments.isEmpty() || !scope.containsAll(departments)))
            throw ApiException.forbidden("只能在自己管理的部门中创建用户");
        for (long dept : departments) if (!dao.departmentExists(dept)) throw ApiException.missing("部门不存在");
        String email = text(body.email());
        String label = body.name() + " (" + body.externalId() + ")";
        if (id == null) {
            id = dao.createUser(body.name(), body.externalId(), email);
            for (long dept : departments) dao.addMembership(id, dept);
            audit(actor, "USER_CREATED", label, null, null, "所属部门 " + departments.size() + " 个");
            return id;
        }
        String previous = dao.lockUser(id).orElseThrow(() -> ApiException.missing("用户不存在"));
        if (scope != null) {
            List<Long> current = dao.lockedUserDepartments(id);
            if (current.stream().noneMatch(scope::contains)) throw ApiException.forbidden("该用户不在你管理的部门中");
            Set<Long> outside = current.stream().filter(d -> !scope.contains(d)).collect(Collectors.toSet());
            Set<Long> wantedOutside = departments.stream().filter(d -> !scope.contains(d)).collect(Collectors.toSet());
            if (!outside.equals(wantedOutside)) throw ApiException.forbidden("不能调整自己管理范围以外的部门成员关系");
            Map<String, Object> user = dao.user(id).orElseThrow();
            boolean profileChanged = !previous.equals(body.externalId()) || !body.name().equals(user.get("name")) || !text(body.email()).equals(user.get("email"));
            if (!outside.isEmpty() && profileChanged) throw ApiException.forbidden("该用户还属于你管理范围以外的部门，只能调整所管部门内的成员关系");
        }
        // Business systems identify users by externalId, so changing it ends existing sessions.
        boolean identityChanged = !previous.equals(body.externalId());
        dao.updateUser(id, body.name(), body.externalId(), email, identityChanged);
        if (identityChanged) {
            identity.renameCredential(id, body.externalId());
            identity.revokeUserSessions(id);
        }
        List<Long> removed = dao.lockedUserDepartments(id).stream().filter(d -> !departments.contains(d)).toList();
        for (long dept : removed) dao.removeMembership(id, dept);
        for (long dept : departments) dao.addMembership(id, dept);
        cache.touchUser(id);
        webhooks.emitAll("user.updated", Map.of("userId", id, "externalId", body.externalId()));
        ArrayList<String> detail = new ArrayList<String>();
        if (identityChanged) detail.add("外部标识由 " + previous + " 变更，旧会话已撤销");
        if (!removed.isEmpty()) detail.add("移出部门 " + removed.size() + " 个，全局角色不变");
        audit(actor, "USER_UPDATED", label, null, null, String.join("；", detail));
        return id;
    }
    @Transactional public void userStatus(long id, boolean enabled, String actor) { userStatus(id, enabled, actor, null); }
    @Transactional public void userStatus(long id, boolean enabled, String actor, Collection<Long> scope) {
        String external = lockOwnedUser(id, scope);
        dao.userStatus(id, enabled);
        if (!enabled) identity.revokeUserSessions(id);
        cache.touchUser(id);
        webhooks.emitAll(enabled ? "user.enabled" : "user.disabled", Map.of("userId", id, "externalId", external));
        audit(actor, enabled ? "USER_ENABLED" : "USER_DISABLED", external, null, null, enabled ? "" : "旧会话已撤销");
    }
    @Transactional public void deleteUser(long id, String actor, Collection<Long> scope) {
        String external = dao.lockUser(id).orElseThrow(() -> ApiException.missing("用户不存在"));
        requireOwned(id, scope);
        dao.deleteUser(id);
        cache.touchUser(id);
        webhooks.emitAll("user.deleted", Map.of("userId", id, "externalId", external));
        audit(actor, "USER_DELETED", external, null, null, "");
    }
    /** A user an operator limited to some departments (scope) may disable, delete or sign out belongs only to those departments. */
    private void requireOwned(long user, Collection<Long> scope) {
        if (scope == null) return;
        List<Long> departments = dao.lockedUserDepartments(user);
        if (departments.isEmpty() || !scope.containsAll(departments)) throw ApiException.forbidden("只能操作完全属于你所管部门的用户");
    }
    /** 现有事务内锁定用户，并校验其全部部门归属。 */
    public String lockOwnedUser(long id, Collection<Long> scope) {
        String external = dao.lockUser(id).orElseThrow(() -> ApiException.missing("用户不存在"));
        requireOwned(id, scope);
        return external;
    }
    @Transactional public int revokeUserSessions(long id, String actor, Collection<Long> scope) {
        String external = dao.lockUser(id).orElseThrow(() -> ApiException.missing("用户不存在"));
        requireOwned(id, scope);
        dao.invalidateUser(id);
        int revoked = identity.revokeUserSessions(id);
        cache.touchUser(id);
        webhooks.emitAll("user.sessions.revoked", Map.of("userId", id, "externalId", external));
        audit(actor, "USER_SESSIONS_REVOKED", external, null, null, "强制下线 " + revoked + " 个会话");
        return revoked;
    }

    /** Per-application request budget; null restores the platform default and 0 disables limiting. */
    @Transactional public void applicationRateLimit(long id, Integer perSecond, String actor) {
        if (dao.setRateLimit(id, perSecond) == 0) throw ApiException.missing("软件不存在");
        audit(actor, "APPLICATION_RATE_LIMIT_UPDATED", "application:" + id, null, id,
                perSecond == null ? "恢复平台默认" : perSecond == 0 ? "不限制" : perSecond + " 次/秒");
    }

    // ---- audit and overview ----
    @Transactional(readOnly=true) public Map<String,Object> events(Long dept, Long app, Visibility visible, String actor, String action, String keyword,
                                     LocalDate from, LocalDate to, int page, int size) {
        Timestamp start = from == null ? null : Timestamp.from(from.atStartOfDay(ZONE).toInstant());
        Timestamp end = to == null ? null : Timestamp.from(to.plusDays(1).atStartOfDay(ZONE).toInstant());
        AuditFilter filter = new RbacDao.AuditFilter(dept, app, visible, actor, action, keyword, start, end);
        return page(dao.events(filter, page, size), page, size);
    }

    private static long number(Object value) { return ((Number) value).longValue(); }
    private static String text(String value) { return Objects.requireNonNullElse(value, "").strip(); }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.melonhub.rbac.service.port.rbac.RbacUseCase.Contact contact(long id, Visibility visible) {
        java.util.List<Long> departments = dao.userDepartments(id);
        if (visible.departments() != null && (departments.isEmpty() || !visible.departments().containsAll(departments)))
            throw com.melonhub.rbac.service.port.error.ApiException.forbidden("不能查看范围外用户的联系方式");
        String name = (String) dao.user(id).orElseThrow(com.melonhub.rbac.service.port.error.ApiException::missing).get("name");
        return new com.melonhub.rbac.service.port.rbac.RbacUseCase.Contact(name, dao.telephone(id).orElse(""));
    }

    private static List<Long> ids(List<Map<String,Object>> items) { return items.stream().map(item -> number(item.get("id"))).toList(); }

    private static void attach(List<Map<String,Object>> items, List<Map<String,Object>> pairs, String ownerColumn, String valueColumn, String field) {
        HashMap<Long, List<Long>> grouped = new HashMap<Long,List<Long>>();
        for (Map<String, Object> pair : pairs) grouped.computeIfAbsent(number(pair.get(ownerColumn)), k -> new ArrayList<>()).add(number(pair.get(valueColumn)));
        for (Map<String, Object> item : items) item.put(field, grouped.getOrDefault(number(item.get("id")), List.of()));
    }
}
