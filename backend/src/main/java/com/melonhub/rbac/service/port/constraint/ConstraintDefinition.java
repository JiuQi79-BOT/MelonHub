package com.melonhub.rbac.service.port.constraint;

import java.util.Map;

/** 一条可持久化的 RBAC2 约束定义。params 由对应类型的 checker 解释。 */
public record ConstraintDefinition(long id, ConstraintScope scope, ConstraintType type,
                                   Map<String, Object> params, boolean enabled) {
}
