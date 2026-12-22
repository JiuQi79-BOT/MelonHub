package com.melonhub.rbac.service.ddd.application.rbac;

import java.util.ArrayList;
import java.util.HashMap;
import com.melonhub.rbac.service.ddd.domain.model.DirectoryUsage;

import com.melonhub.rbac.service.ddd.domain.model.UserMembershipAggregate.UpdatePlan;
import com.melonhub.rbac.service.ddd.domain.repository.PageSlice;
import com.melonhub.rbac.service.ddd.domain.repository.RbacRepositoryPort.AuditQuery;

import com.melonhub.rbac.service.port.constraint.*;

import com.melonhub.rbac.service.ddd.application.common.DddBoundary;
import com.melonhub.rbac.service.port.common.Visibility;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.ddd.domain.model.UserMembershipAggregate;
import com.melonhub.rbac.service.ddd.domain.repository.IdentityRepositoryPort;
import com.melonhub.rbac.service.ddd.domain.repository.PlatformGatewayPorts.CacheGateway;
import com.melonhub.rbac.service.ddd.domain.repository.PlatformGatewayPorts.CryptoGateway;
import com.melonhub.rbac.service.ddd.domain.repository.PlatformGatewayPorts.DomainEventPublisher;
import com.melonhub.rbac.service.ddd.domain.repository.RbacRepositoryPort;
import com.melonhub.rbac.service.ddd.domain.value.DomainException;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：部门、软件、API Key、用户与部门归属、登录会话和审计。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddRbacService implements RbacUseCase {

    private static final int MAX_ACTIVE_KEYS = 10;

    private final RbacRepositoryPort repository;

    private final IdentityRepositoryPort identity;
    private final CacheGateway cache;
    private final DomainEventPublisher events;
    private final CryptoGateway crypto;

    public DddRbacService(RbacRepositoryPort repository,
            IdentityRepositoryPort identity,
            CacheGateway cache,
            DomainEventPublisher events,
            CryptoGateway crypto) {
        this.repository = repository;

        this.identity = identity;
        this.cache = cache;
        this.events = events;
        this.crypto = crypto;

    }

    @Override
    public Map<String, Object> health() {
        boolean database;
        try {
            database = repository.healthy();
        } catch (RuntimeException e) {
            database = false;
        }
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("status", database ? "UP" : "DOWN");
        result.put("database", database ? "UP" : "DOWN");
        result.put("storage", "mysql");
        result.put("cache", cache.health());
        result.put("model", "RBAC2");
        return result;
    }

    @Override
    public void audit(String actor, String action, String target, Long department, Long app, String detail) {
        repository.recordAudit(actor, action, target, department, app, detail, crypto.currentClientAddress());
    }

    // ---- departments ----
    @Override
    public List<Map<String, Object>> departments(Collection<Long> visible) {
        return repository.departments(visible);
    }

    @Override
    @Transactional
    public long department(Requests.Department body, Long id, String actor) {
        return DddBoundary.execute(() -> {
            long deptId;
            if (id == null) {
                deptId = repository.createDepartment(body.name(), body.code());
                audit(actor, "DEPARTMENT_CREATED", body.name(), deptId, null, "编码 " + body.code());
            } else {
                if (repository.updateDepartment(id, body.name(), body.code()) == 0) {
                    throw DomainException.missing("部门不存在");
                }
                deptId = id;
                audit(actor, "DEPARTMENT_UPDATED", body.name(), deptId, null, "编码 " + body.code());
            }
            return deptId;
        });
    }

    @Override
    @Transactional
    public void deleteDepartment(long id, String actor) {
        DddBoundary.run(() -> {
            String[] label = repository.entityLabel("departments", id)
                    .orElseThrow(() -> DomainException.missing("部门不存在"));
            DirectoryUsage.assertDepartmentDeletable(repository.departmentUsage(id));
            repository.deleteDepartment(id);
            audit(actor, "DEPARTMENT_DELETED", label[0], null, null, "编码 " + label[1]);
        });
    }

    // ---- applications and keys ----
    @Override
    public List<Map<String, Object>> applications(Collection<Long> visible) {
        return repository.applications(visible);
    }

    @Override
    @Transactional
    public Map<String, Object> application(Requests.Application body, String actor) {
        long id = repository.createApplication(body.name(), body.code(), text(body.description()), text(body.owner()));
        Map<String, Object> key = issueKey(id, "默认密钥", null, actor);
        audit(actor, "APPLICATION_CREATED", body.name(), null, id, "编码 " + body.code() + "，已生成默认密钥 " + key.get("prefix"));
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("id", id);
        result.put("apiKey", key.get("apiKey"));
        result.put("keyId", key.get("id"));
        return result;
    }

    @Override
    @Transactional
    public long updateApplication(long id, Requests.Application body, String actor) {
        return DddBoundary.execute(() -> {
            if (repository.updateApplication(id, body.name(), body.code(), text(body.description()), text(body.owner())) == 0) {
                throw DomainException.missing("软件不存在");
            }
            audit(actor, "APPLICATION_UPDATED", body.name(), null, id, "编码 " + body.code());
            return id;
        });
    }

    @Override
    @Transactional
    public void applicationStatus(long id, boolean enabled, String actor) {
        DddBoundary.run(() -> {
            if (repository.updateApplicationStatus(id, enabled) == 0) throw DomainException.missing("软件不存在");
            cache.touchApplication(id);
            events.emit(id, enabled ? "application.enabled" : "application.disabled", Map.of());
            audit(actor, enabled ? "APPLICATION_ENABLED" : "APPLICATION_DISABLED", "application:" + id, null, id,
                    enabled ? "" : "已停用软件访问");
        });
    }

    @Override
    @Transactional
    public void deleteApplication(long id, String actor) {
        DddBoundary.run(() -> {
            String[] label = repository.entityLabel("applications", id)
                    .orElseThrow(() -> DomainException.missing("软件不存在"));
            DirectoryUsage.assertApplicationDeletable(repository.applicationUsage(id));
            cache.touchApplication(id);
            repository.deleteApplication(id);
            audit(actor, "APPLICATION_DELETED", label[0], null, id, "编码 " + label[1]);
        });
    }

    @Override
    public List<Map<String, Object>> keys(long app) {
        return DddBoundary.execute(() -> {
            if (!repository.applicationExists(app)) throw DomainException.missing("软件不存在");
            return repository.applicationKeys(app);
        });
    }

    @Override
    @Transactional
    public Map<String, Object> createKey(long app, Requests.ApiKey body, String actor) {
        return DddBoundary.execute(() -> {
            if (!repository.lockApplication(app)) throw DomainException.missing("软件不存在");
            if (repository.lockedActiveKeyCount(app) >= MAX_ACTIVE_KEYS) {
                throw DomainException.conflict("每个软件最多保留 " + MAX_ACTIVE_KEYS + " 个有效密钥，请先吊销不用的密钥");
            }
            Map<String, Object> key = issueKey(app, body.name().strip(), body.expiresInDays(), actor);
            audit(actor, "API_KEY_CREATED", body.name(), null, app,
                    key.get("prefix") + (body.expiresInDays() == null ? "，永不过期" : "，" + body.expiresInDays() + " 天后过期"));
            return key;
        });
    }

    @Override
    @Transactional
    public void revokeKey(long app, long key, String actor) {
        DddBoundary.run(() -> {
            String name = repository.applicationKeyName(app, key).orElseThrow(() -> DomainException.missing("密钥不存在"));
            if (repository.revokeApplicationKey(app, key) == 0) throw DomainException.conflict("密钥已被吊销");
            cache.touchKeys(app);
            events.emit(app, "apikey.revoked", Map.of("keyId", key, "name", name));
            audit(actor, "API_KEY_REVOKED", name, null, app, "key:" + key);
        });
    }

    @Override
    @Transactional
    public String rotateKey(long app, String actor) {
        return DddBoundary.execute(() -> {
            if (!repository.lockApplication(app)) throw DomainException.missing("软件不存在");
            int revoked = repository.revokeAllApplicationKeys(app);
            Map<String, Object> key = issueKey(app, "轮换密钥 " + LocalDate.now(ZONE), null, actor);
            cache.touchKeys(app);
            events.emit(app, "apikey.revoked", Map.of("rotated", true, "revoked", revoked));
            audit(actor, "API_KEY_ROTATED", "application:" + app, null, app,
                    "吊销 " + revoked + " 个旧密钥，新密钥 " + key.get("prefix"));
            return (String) key.get("apiKey");
        });
    }

    private Map<String, Object> issueKey(long app, String name, Integer days, String actor) {
        String key = crypto.generateApiKey();
        String prefix = crypto.apiKeyPrefix(key);
        Instant expires = days == null ? null : Instant.now().truncatedTo(ChronoUnit.SECONDS).plus(days, ChronoUnit.DAYS);
        long id = repository.createApplicationKey(app, name, prefix, crypto.hashToken(key), actor, expires);
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("id", id);
        result.put("name", name);
        result.put("prefix", prefix);
        result.put("apiKey", key);
        result.put("expiresAt", expires);
        return result;
    }

    // ---- users ----
    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> users(String keyword, Long department, Boolean enabled, Collection<Long> visibleDepartments,
                                     int page, int size) {
        PageSlice result = repository.users(keyword, department, enabled, visibleDepartments, page, size);
        attach(result.items(), repository.memberships(ids(result.items())), "user_id", "department_id", "departmentIds");
        return RbacUseCase.page(result.items(), result.total(), page, size);
    }

    @Override
    public List<Map<String, Object>> departmentUsers(long dept) {
        return DddBoundary.execute(() -> {
            if (!repository.departmentExists(dept)) throw DomainException.missing("部门不存在");
            return repository.departmentUsers(dept);
        });
    }

    @Override
    @Transactional
    public long user(Requests.User body, Long id, String actor) {
        return user(body, id, actor, null);
    }

    @Override
    @Transactional
    public long user(Requests.User body, Long id, String actor, Collection<Long> scope) {
        return DddBoundary.execute(() -> {
            LinkedHashSet<Long> departments = new LinkedHashSet<>(body.departmentIds());
            if (id == null) {
                UserMembershipAggregate.assertCreateDepartmentsInScope(departments, scope);
            }
            for (long dept : departments) {
                if (!repository.departmentExists(dept)) throw DomainException.missing("部门不存在");
            }
            String email = text(body.email());
            String label = body.name() + " (" + body.externalId() + ")";
            if (id == null) {
                long createdId = repository.createUser(body.name(), body.externalId(), email);
                for (long dept : departments) repository.addMembership(createdId, dept);
                audit(actor, "USER_CREATED", label, null, null, "所属部门 " + departments.size() + " 个");
                return createdId;
            }
            String previousExternal = repository.lockUser(id).orElseThrow(() -> DomainException.missing("用户不存在"));
            List<Long> currentDepartments = repository.lockedUserDepartments(id);
            Map<String, Object> existingRow = repository.user(id).orElseThrow(() -> DomainException.missing("用户不存在"));
            UserMembershipAggregate aggregate = new UserMembershipAggregate(id, (String) existingRow.get("name"), previousExternal,
                    (String) existingRow.get("email"), currentDepartments);
            UpdatePlan plan = aggregate.planUpdate(body.name(), body.externalId(), body.email(), departments, scope);

            repository.updateUser(id, body.name(), body.externalId(), plan.normalizedEmail(), plan.externalIdChanged());
            if (plan.externalIdChanged()) {
                identity.renameCredential(id, body.externalId());
                identity.revokeUserSessions(id);
            }
            for (long dept : plan.removedDepartments()) repository.removeMembership(id, dept);
            for (long dept : plan.finalDepartments()) repository.addMembership(id, dept);
            cache.touchUser(id);
            events.emitAll("user.updated", Map.of("userId", id, "externalId", body.externalId()));
            audit(actor, "USER_UPDATED", label, null, null, plan.auditDetail(previousExternal));
            return id;
        });
    }

    @Override
    @Transactional
    public void userStatus(long id, boolean enabled, String actor) {
        userStatus(id, enabled, actor, null);
    }

    @Override
    @Transactional
    public void userStatus(long id, boolean enabled, String actor, Collection<Long> scope) {
        DddBoundary.run(() -> {
            String external = lockOwnedUser(id, scope);
            repository.updateUserStatus(id, enabled);
            if (!enabled) identity.revokeUserSessions(id);
            cache.touchUser(id);
            events.emitAll(enabled ? "user.enabled" : "user.disabled", Map.of("userId", id, "externalId", external));
            audit(actor, enabled ? "USER_ENABLED" : "USER_DISABLED", external, null, null, enabled ? "" : "旧会话已撤销");
        });
    }

    @Override
    @Transactional
    public void deleteUser(long id, String actor, Collection<Long> scope) {
        DddBoundary.run(() -> {
            String external = lockOwnedUser(id, scope);
            repository.deleteUser(id);
            cache.touchUser(id);
            events.emitAll("user.deleted", Map.of("userId", id, "externalId", external));
            audit(actor, "USER_DELETED", external, null, null, "");
        });
    }

    @Override
    public String lockOwnedUser(long id, Collection<Long> scope) {
        return DddBoundary.execute(() -> {
            String external = repository.lockUser(id).orElseThrow(() -> DomainException.missing("用户不存在"));
            UserMembershipAggregate aggregate = new UserMembershipAggregate(id, "", external, "", repository.lockedUserDepartments(id));
            aggregate.assertFullyOwnedBy(scope);
            return external;
        });
    }

    @Override
    @Transactional
    public int revokeUserSessions(long id, String actor, Collection<Long> scope) {
        return DddBoundary.execute(() -> {
            String external = lockOwnedUser(id, scope);
            repository.invalidateUser(id);
            int revoked = identity.revokeUserSessions(id);
            cache.touchUser(id);
            events.emitAll("user.sessions.revoked", Map.of("userId", id, "externalId", external));
            audit(actor, "USER_SESSIONS_REVOKED", external, null, null, "强制下线 " + revoked + " 个会话");
            return revoked;
        });
    }

    private static final class LateMembersSignal extends RuntimeException {
        final Set<Long> users;
        LateMembersSignal(Set<Long> users) { super(null, null, false, false); this.users = users; }
    }

    @Override
    @Transactional
    public void applicationRateLimit(long id, Integer perSecond, String actor) {
        DddBoundary.run(() -> {
            if (repository.updateApplicationRateLimit(id, perSecond) == 0) throw DomainException.missing("软件不存在");
            audit(actor, "APPLICATION_RATE_LIMIT_UPDATED", "application:" + id, null, id,
                    perSecond == null ? "恢复平台默认" : perSecond == 0 ? "不限制" : perSecond + " 次/秒");
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> events(Long dept, Long app, Visibility visible, String actor, String action, String keyword,
                                      LocalDate from, LocalDate to, int page, int size) {
        Instant start = from == null ? null : from.atStartOfDay(ZONE).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(ZONE).toInstant();
        AuditQuery query = new RbacRepositoryPort.AuditQuery(dept, app, DddBoundary.toDomainVisibility(visible),
                actor, action, keyword, start, end);
        PageSlice slice = repository.auditEvents(query, page, size);
        return RbacUseCase.page(slice.items(), slice.total(), page, size);
    }

    private static long number(Object value) { return ((Number) value).longValue(); }
    private static String text(String value) { return Objects.requireNonNullElse(value, "").strip(); }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.melonhub.rbac.service.port.rbac.RbacUseCase.Contact contact(long id, Visibility visible) {
        java.util.List<Long> departments = repository.userDepartments(id);
        if (visible.departments() != null && (departments.isEmpty() || !visible.departments().containsAll(departments)))
            throw com.melonhub.rbac.service.port.error.ApiException.forbidden("不能查看范围外用户的联系方式");
        String name = (String) repository.user(id).orElseThrow(com.melonhub.rbac.service.port.error.ApiException::missing).get("name");
        return new com.melonhub.rbac.service.port.rbac.RbacUseCase.Contact(name, repository.telephone(id).orElse(""));
    }

    private static List<Long> ids(List<Map<String, Object>> items) {
        return items.stream().map(item -> number(item.get("id"))).toList();
    }

    private static void attach(List<Map<String, Object>> parents, List<Map<String, Object>> pairs,
                               String ownerKey, String childKey, String field) {
        HashMap<Long, List<Long>> grouped = new HashMap<Long, List<Long>>();
        for (Map<String, Object> pair : pairs) {
            grouped.computeIfAbsent(number(pair.get(ownerKey)), k -> new ArrayList<>()).add(number(pair.get(childKey)));
        }
        for (Map<String, Object> parent : parents) parent.put(field, grouped.getOrDefault(number(parent.get("id")), List.of()));
    }
}
