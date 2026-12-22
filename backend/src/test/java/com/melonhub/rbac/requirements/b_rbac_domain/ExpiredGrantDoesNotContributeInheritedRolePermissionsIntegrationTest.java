package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class ExpiredGrantDoesNotContributeInheritedRolePermissionsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void expiredGrantDoesNotContributeInheritedRolePermissions() throws Exception {
        long parent = role(Set.of(buttonOne), Set.of());
        long child = role(Set.of(), Set.of(parent));
        send(put(grantPath(child)), java.util.Map.of()).andExpect(status().isOk());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        com.melonhub.rbac.entity.GlobalRoleGrant current = persistence.createQuery(
                "select g from GlobalRoleGrant g where g.userId=:u and g.roleId=:r", com.melonhub.rbac.entity.GlobalRoleGrant.class)
                .setParameter("u", user).setParameter("r", child).getSingleResult();
        current.grant("test", java.time.Instant.now().minusSeconds(1));
        persistence.flush();
        persistence.clear();

        send(get(effectivePath(a1)), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.loginAllowed").value(false));
        assertThat(governance.expireAssignments(50)).isPositive();
        assertThat(governance.expireAssignments(50)).isZero();
        send(get(AUTHORIZATION + "/users/" + user + "/roles"), null).andExpect(jsonPath("$").isEmpty());
    }
}
