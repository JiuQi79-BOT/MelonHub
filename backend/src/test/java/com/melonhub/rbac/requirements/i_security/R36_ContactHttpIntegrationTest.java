package com.melonhub.rbac.requirements.i_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.melonhub.rbac.dao.RbacDao;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class R36_ContactHttpIntegrationTest extends SecurityIntegrationSupport {
    private static final String PERSON_NAME = "测试用户";
    private static final String EXTERNAL_ID_PREFIX = "contact-";
    private static final String EMPTY = "", PHONE = "010-00000000", ACTOR = "test";
    private static final String USER_CONTACT_PATH = "/api/admin/users/%s/contact";
    private static final String AUTHORIZATION = "Authorization";
    private static final String ENVELOPE_PREFIX = "enc:";
    private static final String READ_NAME = "SELECT name FROM users WHERE id=?";
    private static final String READ_PHONE = "SELECT telephone FROM users WHERE id=?";
    private static final String CHANGE_EMAIL = "UPDATE users SET email='changed@example.invalid' WHERE id=?";
    private static final String INTEGRITY_VIOLATION = "INTEGRITY_VIOLATION";

    @Autowired RbacDao dao;
    @Autowired EntityManager em;

    @Test void contactRequiresLoginAndDetectsModifiedProfile() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN, null));
        long id = r.user(new Requests.User(PERSON_NAME, EXTERNAL_ID_PREFIX + suffix, EMPTY, List.of(d1)), null, ACTOR);
        String path = USER_CONTACT_PATH.formatted(id);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.telephone").value(EMPTY));
        dao.updateProfile(id, PERSON_NAME, EMPTY, EMPTY, PHONE);
        em.flush();
        em.clear();
        assertThat(db.queryForObject(READ_NAME, String.class, id)).startsWith(ENVELOPE_PREFIX);
        assertThat(db.queryForObject(READ_PHONE, String.class, id)).startsWith(ENVELOPE_PREFIX);
        mvc.perform(get(path).header(AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(PERSON_NAME)).andExpect(jsonPath("$.telephone").value(PHONE));
        em.clear();
        db.update(CHANGE_EMAIL, id);
        mvc.perform(get(path).header(AUTHORIZATION, token)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INTEGRITY_VIOLATION));
    }
}
