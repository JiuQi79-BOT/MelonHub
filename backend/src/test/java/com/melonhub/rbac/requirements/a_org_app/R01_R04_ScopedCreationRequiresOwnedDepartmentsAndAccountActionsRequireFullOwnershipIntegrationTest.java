package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_ScopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnershipIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @Test
    void scopedCreationRequiresOwnedDepartmentsAndAccountActionsRequireFullOwnership() {
        List<Long> scope = List.of(d1);
        for (List<Long> departments : List.of(List.<Long>of(), List.of(d2), List.of(d1, d2))) {
            assertThatThrownBy(() -> r.user(new Requests.User("New", external + "-new", "", departments), null, "test", scope))
                    .isInstanceOf(ApiException.class);
        }
        long id = r.user(new Requests.User("New", external + "-new", "", List.of(d1)), null, "test", scope);
        assertThat(r.revokeUserSessions(id, "test", scope)).isZero();
        r.userStatus(id, false, "test", scope);
        assertThat(r.users(external + "-new", null, false, scope, 1, 10).get("total")).isEqualTo(1L);
        r.userStatus(id, true, "test", scope);
        r.user(new Requests.User("Renamed", external + "-new", "", List.of()), id, "test", scope);
        assertThatThrownBy(() -> r.lockOwnedUser(id, scope)).isInstanceOf(ApiException.class);
        r.deleteUser(id, "test", null);
        assertThat(r.users(external + "-new", null, null, null, 1, 10).get("total")).isEqualTo(0L);
    }
}
