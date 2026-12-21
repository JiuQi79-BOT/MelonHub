package com.melonhub.rbac.service.structured.governance;

import com.melonhub.rbac.dto.Requests.UserImportRow;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Path.Node;
import java.util.Iterator;
import java.util.Optional;

import com.melonhub.rbac.service.port.constraint.*;

import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.melonhub.rbac.cache.PermissionCache;
import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Access governance: employee access requests with approval, periodic access reviews, time-bound assignments,
 * bulk user import, permission manifests and reverse lookup. Approvals and revocations invalidate contexts and
 * notify webhooks exactly like direct console changes.
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredGovernanceService implements GovernanceUseCase {

    private final RbacDao dao;

    private final PermissionCache cache;
    private final RbacUseCase rbac;
    private final WebhookUseCase webhooks;
    private final Validator validator;

    public StructuredGovernanceService(RbacDao dao,
            PermissionCache cache,
            RbacUseCase rbac,
            WebhookUseCase webhooks,
            Validator validator) {
        this.dao = dao; this.cache = cache; this.rbac = rbac; this.webhooks = webhooks;
        this.validator = validator;
    }

    // ---- assignment expiry ----
    /**
     * Deletes one batch of lapsed assignments, refreshes cached checks of the affected users and announces each
     * expiry once per user and domain, even when several instances run the job at the same time.
     */
    @Transactional public int expireAssignments(int limit) {
        int expired = 0;
        for (Map<String, Object> row : dao.lapsedAssignments(limit)) {
            long user = ((Number) row.get("userId")).longValue();
            long role = ((Number) row.get("roleId")).longValue();
            if (dao.deleteLapsedAssignment(user, role) == 0) continue;
            cache.touchUser(user);
            webhooks.emitAll("user.roles.expired", Map.of("userId", user));
            rbac.audit("system", "GLOBAL_ROLE_EXPIRED", String.valueOf(user), null, null, "角色 " + role);
            expired++;
        }
        return expired;
    }

    // ---- bulk user import ----
    /**
     * Creates or updates users by external id and adds department memberships; import never removes memberships.
     * Each row is validated on its own and a bad row is reported in failed without affecting the others. An
     * existing user's external id is never rewritten, so a concurrent console change of it is not undone.
     */
    @Transactional public Map<String,Object> importUsers(Requests.UserImport body, String actor) {
        LinkedHashSet<String> codes = new LinkedHashSet<String>();
        for (UserImportRow row : body.users()) if (row != null && row.departmentCodes() != null) codes.addAll(row.departmentCodes());
        codes.removeIf(Objects::isNull);
        HashMap<String, Long> departmentByCode = new HashMap<String,Long>();
        for (Map<String, Object> row : dao.departmentIdsByCodes(codes)) departmentByCode.put((String) row.get("code"), number(row.get("id")));
        int created = 0, updated = 0;
        ArrayList<Map<String, Object>> failures = new ArrayList<Map<String,Object>>();
        int line = 0;
        for (UserImportRow row : body.users()) {
            line++;
            try {
                invalid(row);
                LinkedHashSet<Long> wanted = new LinkedHashSet<Long>();
                for (String code : row.departmentCodes()) {
                    Long dept = departmentByCode.get(code);
                    if (dept == null) throw ApiException.missing("部门编码不存在: " + code);
                    wanted.add(dept);
                }
                String email = row.email() == null ? null : row.email().strip();
                Optional<Long> existing = dao.lockUserByExternal(row.externalId());
                long userId;
                if (existing.isPresent()) {
                    userId = existing.get();
                    dao.updateProfile(userId, row.name().strip(), email, row.position(), row.telephone());
                    updated++;
                } else {
                    userId = dao.createUser(row.name().strip(), row.externalId(), email == null ? "" : email,
                            row.position(), row.telephone());
                    created++;
                }
                HashSet<Long> current = new HashSet<>(dao.lockedUserDepartments(userId));
                for (long dept : wanted) if (!current.contains(dept)) dao.addMembership(userId, dept);
            } catch (ApiException | DataIntegrityViolationException e) {
                LinkedHashMap<String, Object> failure = new LinkedHashMap<String,Object>();
                failure.put("line", line);
                failure.put("externalId", row == null ? null : row.externalId());
                failure.put("error", e instanceof ApiException ? e.getMessage() : "外部标识已存在或关联数据冲突");
                failures.add(failure);
            }
        }
        rbac.audit(actor, "USER_IMPORTED", "users", null, null, "新建 " + created + "，更新 " + updated + "，失败 " + failures.size());
        LinkedHashMap<String, Object> result = new LinkedHashMap<String,Object>();
        result.put("created", created);
        result.put("updated", updated);
        result.put("failed", failures);
        return result;
    }

    private void invalid(Requests.UserImportRow row) {
        if (row == null) throw ApiException.bad("该行为空");
        TreeSet<String> fields = new TreeSet<String>();
        for (ConstraintViolation<UserImportRow> violation : validator.validate(row)) {
            Iterator<Node> node = violation.getPropertyPath().iterator();
            fields.add(node.hasNext() ? node.next().getName() : "row");
        }
        if (!fields.isEmpty()) throw ApiException.bad("字段 " + String.join("、", fields) + " 缺失或格式不正确");
    }

    private static long number(Object value) { return ((Number) value).longValue(); }

}
