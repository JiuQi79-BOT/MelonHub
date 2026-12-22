package com.melonhub.rbac.requirements.j_cache_reactive;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import org.junit.jupiter.api.Test;

abstract class R37_LogHttpIntegrationFixture extends SecurityIntegrationSupport {
    static final String PATH = "/api/admin/audit/runtime";

}
