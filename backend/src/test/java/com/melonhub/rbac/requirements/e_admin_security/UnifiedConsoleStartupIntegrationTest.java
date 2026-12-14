package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dao.AuthDao;
import com.melonhub.rbac.security.Credentials;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"melonhub.identity.unified-console-enabled=true", "melonhub.admin-password-reset=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
class UnifiedConsoleStartupIntegrationTest {
    private static final String BOOTSTRAP_USERNAME = "unified-startup-" + Credentials.token().substring(0, 12);

    @Autowired AuthDao accounts;
    @Autowired MockMvc mvc;
    @Value("${melonhub.admin-username}") String configuredUsername;

    @DynamicPropertySource
    static void bootstrapUsername(DynamicPropertyRegistry properties) {
        properties.add("melonhub.admin-username", () -> BOOTSTRAP_USERNAME);
    }

    @Test
    void startupInUnifiedModeDoesNotCreateLegacyAdministrator() throws Exception {
        assertThat(accounts.accountExists(configuredUsername)).isFalse();
        mvc.perform(post("/api/auth/login")).andExpect(status().isGone());
    }
}
