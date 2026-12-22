package com.melonhub.rbac.requirements.f_audit_guard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.net.URI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R22_NonCanonicalPathsCannotBypassAuthenticationIntegrationTest extends R22_ApiGuardSecurityIntegrationFixture {
    @ParameterizedTest
    @DisplayName("R22 非规范路径（分号/编码/双斜杠）不能绕过认证返回 400")
    @MethodSource("nonCanonicalPaths")
    void nonCanonicalPathsCannotBypassAuthentication(String path) throws Exception {
        mvc.perform(get(URI.create(path))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PATH"));
    }
}
