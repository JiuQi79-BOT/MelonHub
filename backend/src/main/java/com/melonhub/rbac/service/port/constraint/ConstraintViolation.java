package com.melonhub.rbac.service.port.constraint;

/** 稳定的约束失败信息。 */
public record ConstraintViolation(long constraintId, String code, String message) {
}
