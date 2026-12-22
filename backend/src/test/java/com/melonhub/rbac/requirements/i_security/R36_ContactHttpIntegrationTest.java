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
    @Autowired RbacDao dao;
    @Autowired EntityManager em;

    @Test void contactRequiresLoginAndDetectsModifiedProfile() throws Exception {
        String token = login(account(AdminPrincipal.SUPER_ADMIN,null));
        long id = r.user(new Requests.User("测试用户","contact-"+suffix,"",List.of(d1)),null,"test");
        String path = "/api/admin/users/"+id+"/contact";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.telephone").value(""));
        String phone = "010-00000000";
        dao.updateProfile(id,"测试用户","","",phone);
        em.flush();
        em.clear();
        assertThat(db.queryForObject("SELECT name FROM users WHERE id=?",String.class,id)).startsWith("enc:");
        assertThat(db.queryForObject("SELECT telephone FROM users WHERE id=?",String.class,id)).startsWith("enc:");
        mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("测试用户")).andExpect(jsonPath("$.telephone").value(phone));
        em.clear();
        db.update("UPDATE users SET email='changed@example.invalid' WHERE id=?",id);
        mvc.perform(get(path).header("Authorization",token)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTEGRITY_VIOLATION"));
    }
}
