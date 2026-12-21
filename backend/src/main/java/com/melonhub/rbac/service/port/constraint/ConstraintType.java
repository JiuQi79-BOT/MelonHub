package com.melonhub.rbac.service.port.constraint;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** 开放的类型标识，数据库列和分派逻辑不依赖枚举常量集合。 */
public record ConstraintType(@JsonValue String value) {
    public static final ConstraintType CARDINALITY = new ConstraintType("CARDINALITY");
    public static final ConstraintType MUTUAL_EXCLUSION = new ConstraintType("MUTUAL_EXCLUSION");
    public static final ConstraintType CO_OCCURRENCE = new ConstraintType("CO_OCCURRENCE");

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public ConstraintType {
        if (value == null || !value.matches("[A-Z][A-Z0-9_]{0,63}")) throw new IllegalArgumentException("约束类型无效");
    }
    @Override public String toString() { return value; }
}
