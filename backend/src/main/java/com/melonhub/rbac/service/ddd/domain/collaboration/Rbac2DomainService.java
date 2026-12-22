package com.melonhub.rbac.service.ddd.domain.collaboration;

import com.melonhub.rbac.service.port.constraint.*;
import com.melonhub.rbac.service.ddd.domain.model.*;
import java.util.List;
import java.util.function.Function;

/** 按关系选择负责维护不变量的聚合。 */
public final class Rbac2DomainService {
    public List<ConstraintViolation> check(ConstraintScope scope, List<ConstraintDefinition> rules,
            Function<ConstraintDefinition, ConstraintContext> projected, List<ConstraintChecker> checkers) {
        return scope == ConstraintScope.USER_ROLE
                ? new UserAggregate(rules, projected).checkConstraints(checkers)
                : new RoleAggregate(rules, projected).checkConstraints(checkers);
    }
}
