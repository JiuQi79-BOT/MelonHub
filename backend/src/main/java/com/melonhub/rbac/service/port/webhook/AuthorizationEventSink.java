package com.melonhub.rbac.service.port.webhook;

import java.util.Map;

/** 在当前事务内记录应用授权变更事件。 */
public interface AuthorizationEventSink {
    void emit(long app, String type, Map<String, Object> data);
}
