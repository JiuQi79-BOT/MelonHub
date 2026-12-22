package com.melonhub.rbac.requirements.f_audit_guard;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 核对管理菜单请求的完成日志与脱敏边界。 对应需求：R22（见 doc/requirements.md）。 */
@ExtendWith(OutputCaptureExtension.class)
abstract class R22_ApiGuardRequestLogUnitFixture {
    protected static final String REQUEST_ID = "menu-test-1234", TRACE_HEADER = "X-Request-Id";
    protected static final String ACCOUNTS = "/api/admin/accounts/42", ACCOUNTS_ROUTE = "/api/admin/accounts/{id}";
    protected static final String TOKEN = "private-test-token", SEARCH = "private-search-value";
    protected static final String RETIRED_LOGIN = "/api/auth/login", RETIRED_CODE = "LEGACY_ADMIN_AUTH_RETIRED";
    protected static final String LOG = "requestId=" + REQUEST_ID + " method=GET route=" + ACCOUNTS_ROUTE + " status=403 durationMs=";
    protected static final int REQUEST_LIMIT = 10, FORBIDDEN_STATUS = 403, RETIRED_STATUS = 410;
}
