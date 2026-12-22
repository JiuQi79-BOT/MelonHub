package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;

/** 验证 R20 中旧管理员数字 ID、凭据和会话的兼容行为。 */
abstract class R20_LegacyAdminAuthAndSessionIntegrationFixture extends SecurityIntegrationSupport {

    protected static final int MAX_FAILURES = 5, IDLE_TIMEOUT_EXCEEDED_MINUTES = 31, SESSION_SECONDS = 600;
    protected static final int PASSWORD_BYTES = 72, OVERSIZED_MULTIBYTE_LENGTH = 25;
    protected static final String WRONG_PREFIX = "wrong-password-", MISSING_PREFIX = "missing-", BYTES_PREFIX = "bytes-";
    protected static final String WIDE_PREFIX = "wide-", WRONG_CURRENT = "not-the-password";
    protected static final String NEXT_PASSWORD = PASSWORD + "-next", RESET_PASSWORD = PASSWORD + "-reset";
    protected static final String BAD_CREDENTIALS = "BAD_CREDENTIALS", ACCOUNT_LOCKED = "ACCOUNT_LOCKED", DISABLED = "ACCOUNT_DISABLED";
    protected static final String MAX_PASSWORD = "a".repeat(PASSWORD_BYTES), TOO_LONG = MAX_PASSWORD + "b";
    protected static final String WIDE_PASSWORD = "密".repeat(OVERSIZED_MULTIBYTE_LENGTH);
    protected static final String IPV4_LOOPBACK = "127.0.0.1";
}
