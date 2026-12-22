package com.melonhub.rbac.service.port.common;

import com.melonhub.rbac.security.ApplicationCaller;

/** 把有效的软件密钥解析为应用主体。 */
public interface ApplicationKeyAuthenticator {
    ApplicationCaller application(String key);
}
