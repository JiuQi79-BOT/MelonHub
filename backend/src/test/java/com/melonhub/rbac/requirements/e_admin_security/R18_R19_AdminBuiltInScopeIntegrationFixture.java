package com.melonhub.rbac.requirements.e_admin_security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;

/** 对应需求：R18、R19（见 doc/requirements.md）。 */
abstract class R18_R19_AdminBuiltInScopeIntegrationFixture extends SecurityIntegrationSupport {

    protected static final Map<String, Object> LOGIN_PERMISSION = Map.of(
            "name", "登录", "code", "login", "kind", "LOGIN", "sortOrder", 0, "enabled", true);
    protected static final Requests.ApiKey KEY = new Requests.ApiKey("k", null);
    protected static final Requests.Enabled DISABLE = new Requests.Enabled(false);
    protected static final String DEPARTMENT_NAME = "x", DEPARTMENT_PREFIX = "x-";
    protected static final String SHORT_PASSWORD = "too-short", SHORT_USER_PREFIX = "short-";
    protected static final Requests.AccountUpdate DEMOTE = new Requests.AccountUpdate(null, AdminPrincipal.ADMIN, true, null);
}
