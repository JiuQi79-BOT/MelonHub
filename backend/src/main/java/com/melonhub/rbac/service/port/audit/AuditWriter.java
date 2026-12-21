package com.melonhub.rbac.service.port.audit;

/** 统一的业务审计写入入口，与调用方事务一起提交。 */
public interface AuditWriter {
    default void audit(String actor, String action, String target, Long department, Long app) {
        audit(actor, action, target, department, app, "");
    }

    void audit(String actor, String action, String target, Long department, Long app, String detail);
}
