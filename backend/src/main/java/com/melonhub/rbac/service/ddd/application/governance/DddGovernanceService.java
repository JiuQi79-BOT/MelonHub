package com.melonhub.rbac.service.ddd.application.governance;

import com.melonhub.rbac.dto.Requests.UserImportRow;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Path.Node;
import java.util.Iterator;
import java.util.Optional;

import com.melonhub.rbac.service.port.constraint.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import com.melonhub.rbac.service.ddd.domain.repository.PlatformGatewayPorts.CacheGateway;
import com.melonhub.rbac.service.ddd.domain.repository.PlatformGatewayPorts.DomainEventPublisher;
import com.melonhub.rbac.service.ddd.domain.repository.RbacRepositoryPort;
import com.melonhub.rbac.service.ddd.domain.value.DomainException;
import com.melonhub.rbac.service.port.governance.GovernanceUseCase;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用服务：授权治理（角色申请审批、定期权限复核、分配到期清理、批量导入、清单同步与反查报表）。
 */
@Service
@ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "ddd")
public class DddGovernanceService implements GovernanceUseCase {

    private final RbacRepositoryPort rbacRepo;

    private final CacheGateway cache;
    private final RbacUseCase rbac;
    private final DomainEventPublisher events;
    private final Validator validator;

    public DddGovernanceService(RbacRepositoryPort rbacRepo,
            CacheGateway cache,
            RbacUseCase rbac,
            DomainEventPublisher events,
            Validator validator) {

        this.rbacRepo = rbacRepo;

        this.cache = cache;
        this.rbac = rbac;
        this.events = events;
        this.validator = validator;
    }

    @Override
    @Transactional
    public int expireAssignments(int limit) {
        int expired = 0;
        for (Map<String, Object> row : rbacRepo.lapsedAssignments(limit)) {
            long user = ((Number) row.get("userId")).longValue();
            long role = ((Number) row.get("roleId")).longValue();
            if (rbacRepo.deleteLapsedAssignment(user, role) == 0) continue;
            cache.touchUser(user);
            events.emitAll("user.roles.expired", Map.of("userId", user));
            rbac.audit("system", "GLOBAL_ROLE_EXPIRED", String.valueOf(user), null, null, "角色 " + role);
            expired++;
        }
        return expired;
    }

    @Override
    @Transactional
    public Map<String, Object> importUsers(Requests.UserImport body, String actor) {
        LinkedHashSet<String> codes = new LinkedHashSet<String>();
        for (UserImportRow row : body.users()) if (row != null && row.departmentCodes() != null) codes.addAll(row.departmentCodes());
        codes.removeIf(Objects::isNull);
        HashMap<String, Long> departmentByCode = new HashMap<String, Long>();
        for (Map<String, Object> row : rbacRepo.departmentIdsByCodes(codes)) departmentByCode.put((String) row.get("code"), number(row.get("id")));
        int created = 0, updated = 0;
        ArrayList<Map<String, Object>> failures = new ArrayList<Map<String, Object>>();
        int line = 0;
        for (UserImportRow row : body.users()) {
            line++;
            try {
                validateImportRow(row);
                LinkedHashSet<Long> wanted = new LinkedHashSet<Long>();
                for (String code : row.departmentCodes()) {
                    Long dept = departmentByCode.get(code);
                    if (dept == null) throw DomainException.missing("部门编码不存在: " + code);
                    wanted.add(dept);
                }
                String email = row.email() == null ? null : row.email().strip();
                Optional<Long> existing = rbacRepo.lockUserByExternalId(row.externalId());
                long userId;
                if (existing.isPresent()) {
                    userId = existing.get();
                    rbacRepo.updateUserProfile(userId, row.name().strip(), email, row.position(), row.telephone());
                    updated++;
                } else {
                    userId = rbacRepo.createUser(row.name().strip(), row.externalId(), email == null ? "" : email,
                            row.position(), row.telephone());
                    created++;
                }
                HashSet<Long> current = new HashSet<>(rbacRepo.lockedUserDepartments(userId));
                for (long dept : wanted) if (!current.contains(dept)) rbacRepo.addMembership(userId, dept);
            } catch (DomainException | ApiException | DataIntegrityViolationException e) {
                LinkedHashMap<String, Object> failure = new LinkedHashMap<String, Object>();
                failure.put("line", line);
                failure.put("externalId", row == null ? null : row.externalId());
                failure.put("error", (e instanceof DomainException || e instanceof ApiException)
                        ? e.getMessage() : "外部标识已存在或关联数据冲突");
                failures.add(failure);
            }
        }
        rbac.audit(actor, "USER_IMPORTED", "users", null, null,
                "新建 " + created + "，更新 " + updated + "，失败 " + failures.size());
        LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("created", created);
        result.put("updated", updated);
        result.put("failed", failures);
        return result;
    }

    private void validateImportRow(Requests.UserImportRow row) {
        if (row == null) throw DomainException.bad("该行为空");
        TreeSet<String> fields = new TreeSet<String>();
        for (ConstraintViolation<UserImportRow> violation : validator.validate(row)) {
            Iterator<Node> node = violation.getPropertyPath().iterator();
            fields.add(node.hasNext() ? node.next().getName() : "row");
        }
        if (!fields.isEmpty()) throw DomainException.bad("字段 " + String.join("、", fields) + " 缺失或格式不正确");
    }

    private static long number(Object value) { return ((Number) value).longValue(); }

}
