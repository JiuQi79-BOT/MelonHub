package com.melonhub.rbac.service.port.constraint;

/** 可扩展的 RBAC2 约束类型。新增类型通过 checker 注册，不修改引擎。 */
public enum ConstraintType {
    CARDINALITY,
    MUTUAL_EXCLUSION,
    CO_OCCURRENCE
}
