package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_ScopedMembershipChangesCannotEditAnOutsideDepartmentOrSharedProfileIntegrationTest extends com.melonhub.rbac.requirements.support.RbacIntegrationSupport {
    @Test
    void scopedMembershipChangesCannotEditAnOutsideDepartmentOrSharedProfile() {
        List<Long> scope = List.of(d1);
        assertThatThrownBy(() -> r.user(new Requests.User("User", external, "", List.of(d1)), u1, "test", scope))
                .isInstanceOf(ApiException.class).hasMessageContaining("范围");
        assertThatThrownBy(() -> r.user(new Requests.User("User", external, "changed@example.com", List.of(d1, d2)), u1, "test", scope))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.user(new Requests.User("Other", external, "", List.of(d1, d2)), u1, "test", scope))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.user(new Requests.User("User", "modified", "", List.of(d1, d2)), u1, "test", scope))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteUser(u1, "test", scope)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.user(new Requests.User("User", external, "", List.of(d1)), u2, "test", List.of(d2)))
                .isInstanceOf(ApiException.class);
        assertThat(r.user(new Requests.User("User", external, "", List.of(d2)), u1, "test", scope)).isEqualTo(u1);
        assertThat(r.users(external, d1, true, scope, 1, 10).get("total")).isEqualTo(1L);
        assertThat(r.users(external, d2, true, List.of(d2), 1, 10).get("total")).isEqualTo(1L);
    }
}
