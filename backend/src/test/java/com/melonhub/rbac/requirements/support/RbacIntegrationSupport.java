package com.melonhub.rbac.requirements.support;

import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.melonhub.rbac.CloudTestDatabaseGuard;
import com.melonhub.rbac.dao.AuthDao;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import com.melonhub.rbac.service.port.rbac.RbacUseCase;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 组织、软件和 API Key 集成测试共用数据。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
@ContextConfiguration(initializers = CloudTestDatabaseGuard.class)
public abstract class RbacIntegrationSupport {
    @Autowired protected RbacUseCase r;
    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper mapper;
    @Autowired protected JdbcTemplate db;
    @Autowired protected AuthDao authDao;
    @Value("${melonhub.admin-username}") protected String adminUser;

    protected long d1, d2, a1, a2, u1, u2;
    protected String external, key1, key2;

    @BeforeEach
    protected void fixture() {
        String suffix = Credentials.token().substring(0, 12);
        external = "user-" + suffix;
        d1 = r.department(new Requests.Department("First", "d1-" + suffix), null, "test");
        d2 = r.department(new Requests.Department("Second", "d2-" + suffix), null, "test");
        Map<String, Object> app1 = r.application(new Requests.Application("One", "a1-" + suffix, ""), "test");
        a1 = ((Number) app1.get("id")).longValue();
        key1 = (String) app1.get("apiKey");
        Map<String, Object> app2 = r.application(new Requests.Application("Two", "a2-" + suffix, ""), "test");
        a2 = ((Number) app2.get("id")).longValue();
        key2 = (String) app2.get("apiKey");
        u1 = r.user(new Requests.User("User", external, "", List.of(d1, d2)), null, "test");
        u2 = r.user(new Requests.User("Other", external + "-other", "", List.of(d1)), null, "test");
        }

}
