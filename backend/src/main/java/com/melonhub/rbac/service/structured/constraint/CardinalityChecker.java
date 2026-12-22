package com.melonhub.rbac.service.structured.constraint;

import com.melonhub.rbac.service.port.constraint.*;
import java.util.*;

@org.springframework.stereotype.Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class CardinalityChecker implements ConstraintChecker {
    @Override public boolean supports(ConstraintType type) { return ConstraintType.CARDINALITY.equals(type); }

    private long number(ConstraintDefinition rule, String key, long fallback) {
        Object v = rule.params().get(key);
        if (v == null) return fallback;
        if (!(v instanceof Integer || v instanceof Long)) return -1;
        return ((Number) v).longValue();
    }

    private long minimum(ConstraintDefinition rule) { return number(rule, "minimum", 0); }
    private long maximum(ConstraintDefinition rule) { return number(rule, "maximum", Integer.MAX_VALUE); }

    @Override public boolean accepts(ConstraintDefinition rule) {
        return (rule.params().containsKey("minimum") || rule.params().containsKey("maximum"))
                && minimum(rule) >= 0 && maximum(rule) >= minimum(rule) && maximum(rule) <= Integer.MAX_VALUE;
    }

    @Override public Optional<ConstraintViolation> validate(ConstraintDefinition rule, ConstraintContext context) {
        Set<Long> ids = rule.scope() == ConstraintScope.USER_ROLE ? context.roleIds() : context.permissionIds();
        return ids.size() < minimum(rule) || ids.size() > maximum(rule)
                ? Optional.of(new ConstraintViolation(rule.id(), "CONSTRAINT_CARDINALITY", "关系数量超出允许范围"))
                : Optional.empty();
    }
}
