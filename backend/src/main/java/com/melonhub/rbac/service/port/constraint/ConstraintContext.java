package com.melonhub.rbac.service.port.constraint;

import java.util.Set;

/** 约束校验时的关系快照，集合由调用方在写入前构造。 */
public record ConstraintContext(long userId, long roleId, Set<Long> roleIds,
                                Set<Long> permissionIds, long applicationId, String operation) {
}
