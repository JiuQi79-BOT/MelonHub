package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** R01、R04 独立用例。 */
class R01_R04_MissingTargetsRejectMutationsBeforeSideEffectsIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @Test
    void missingTargetsRejectMutationsBeforeSideEffects() {
        long absent = Long.MAX_VALUE;
        var missingUser = new Requests.User("Missing", external + "-absent", "", List.of(absent));
        assertThatThrownBy(() -> r.user(missingUser, null, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.department(new Requests.Department("Missing", "missing"), absent, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteDepartment(absent, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteUser(absent, "test", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.applicationRateLimit(absent, 100, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.updateApplication(absent, new Requests.Application("Missing", "missing", ""), "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.applicationStatus(absent, false, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.deleteApplication(absent, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.createKey(absent, new Requests.ApiKey("x", 1), "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.keys(absent)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.revokeKey(absent, 1, "test")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> r.rotateKey(absent, "test")).isInstanceOf(ApiException.class);
    }
}
