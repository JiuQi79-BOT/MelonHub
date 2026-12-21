package com.melonhub.rbac.service.structured.constraint;

import com.melonhub.rbac.service.port.constraint.*;
import java.util.*;

@org.springframework.stereotype.Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class CoOccurrenceChecker implements ConstraintChecker {
    @Override public boolean supports(ConstraintType type) { return ConstraintType.CO_OCCURRENCE.equals(type); }

    private long number(ConstraintDefinition rule, String key, long fallback) {
        Object v = rule.params().get(key);
        if (v == null) return fallback;
        if (!(v instanceof Integer || v instanceof Long)) return -1;
        return ((Number) v).longValue();
    }

    private long id(ConstraintDefinition rule, String side) {
        return number(rule, side + (rule.scope() == ConstraintScope.USER_ROLE ? "RoleId" : "PermissionId"), -1);
    }

    @Override public boolean accepts(ConstraintDefinition rule) {
        long a = id(rule, "required"), b = id(rule, "companion");
        return a > 0 && b > 0 && a != b;
    }

    @Override public Optional<ConstraintViolation> validate(ConstraintDefinition rule, ConstraintContext context) {
        Set<Long> ids = rule.scope() == ConstraintScope.USER_ROLE ? context.roleIds() : context.permissionIds();
        return ids.contains(id(rule, "required")) && !ids.contains(id(rule, "companion"))
                ? Optional.of(new ConstraintViolation(rule.id(), "CONSTRAINT_CO_OCCURRENCE", "缺少必须同时持有的关联项"))
                : Optional.empty();
    }
}
