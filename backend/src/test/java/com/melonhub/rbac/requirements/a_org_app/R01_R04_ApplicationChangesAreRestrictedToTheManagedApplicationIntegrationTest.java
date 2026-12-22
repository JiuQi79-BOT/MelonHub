package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R01_R04_ApplicationChangesAreRestrictedToTheManagedApplicationIntegrationTest extends R01_R04_OrgUserAndAppIntegrationFixture {
    @DisplayName("R3/R4 受限应用管理员可维护本应用，但不能登记应用或更改范围外应用")
    @Test void applicationChangesAreRestrictedToTheManagedApplication() throws Exception {
        String scoped = login(account(AdminPrincipal.ADMIN, List.of(a1)));
        var details = new Requests.Application(UPDATED, EDITED + suffix, DETAIL, OWNER);
        assertThat(ids(exchange(get(APPS).header("Authorization", scoped), null, OK))).containsExactly(a1);
        exchange(put(appPath(a1)).header("Authorization", scoped), details, OK);
        exchange(put(appPath(a1) + RATE).header("Authorization", scoped), new Requests.RateLimitUpdate(LIMITS.get(0)), OK);
        exchange(post(APPS).header("Authorization", scoped), details, FORBIDDEN);
        exchange(put(appPath(a2)).header("Authorization", scoped), details, FORBIDDEN);
        exchange(patch(appPath(a2) + STATUS).header("Authorization", scoped), DISABLED, FORBIDDEN);
        exchange(delete(appPath(a2)).header("Authorization", scoped), null, FORBIDDEN);
        exchange(get(appPath(a2) + KEYS).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(appPath(a2) + KEYS).header("Authorization", scoped), PERMANENT, FORBIDDEN);
        exchange(delete(appPath(a2) + KEYS + "/" + UNKNOWN).header("Authorization", scoped), null, FORBIDDEN);
        exchange(post(appPath(a2) + ROTATE).header("Authorization", scoped), null, FORBIDDEN);
        exchange(put(appPath(a2) + RATE).header("Authorization", scoped), new Requests.RateLimitUpdate(LIMITS.get(0)), FORBIDDEN);
        assertThat(item(APPS, a2).required("rateLimit").isNull()).isTrue();
    }
}
