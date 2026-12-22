package com.melonhub.rbac.service.port.authorization;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 授权写入需检查并锁定的用户及应用。 */
public interface AuthorizationSubjects {
    List<Long> lockUsers(Collection<Long> ids);
    Optional<Map<String, Object>> user(long id);
    boolean applicationExists(long id);
}
