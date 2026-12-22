package com.melonhub.rbac.service.fullpower.domain.collaboration;

import com.melonhub.rbac.service.port.constraint.*;
import java.util.List;

/** 为领域对象提供按策略装配的仓储和插件。 */
public record ConstraintDependencies(ConstraintRepository repository, List<ConstraintChecker> checkers) {}
