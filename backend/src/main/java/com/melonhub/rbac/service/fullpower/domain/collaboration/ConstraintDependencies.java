package com.melonhub.rbac.service.fullpower.domain.collaboration;

import com.melonhub.rbac.service.port.constraint.*;
import java.util.List;

/** 为领域对象提供按策略装配的仓储和插件。 */
@org.springframework.stereotype.Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "melonhub.backend-strategy", havingValue = "fullpower")
public record ConstraintDependencies(ConstraintRepository repository, List<ConstraintChecker> checkers) {}
