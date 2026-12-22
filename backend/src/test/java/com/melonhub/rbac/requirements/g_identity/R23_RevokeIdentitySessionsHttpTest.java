package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class R23_RevokeIdentitySessionsHttpTest extends CourseIdentityHttpFixture {
    @Test
    void revokingIdentitySessionsReportsTheCountAndKeepsGlobalRoles() throws Exception {
        String sessions = USERS + "/" + user + SESSION_REVOKE;
        assertThat(call(delete(sessions), null, OK).required("revoked").asInt()).isZero();
        exchange(delete(sessions), null, UNAUTHORIZED);
        String auditor = login(account(AdminPrincipal.AUDITOR, null));
        exchange(delete(sessions).header(AUTHORIZATION, auditor), null, FORBIDDEN);
        call(delete(USERS + "/" + UNKNOWN + SESSION_REVOKE), null, MISSING);

        long otherPermission = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long otherRole = role(OTHER_ROLE_PREFIX + suffix, NONE, Set.of(otherPermission));
        call(put(grant(otherRole)), Map.of(), OK);
        String first = courseToken();
        String second = identityToken(OTHER_APP_PREFIX + suffix);
        exchange(get(ME).header(AUTHORIZATION, first), null, OK);
        exchange(get(ME).header(AUTHORIZATION, second), null, OK);
        assertThat(call(delete(sessions), null, OK).required("revoked").asInt()).isEqualTo(TWO_SESSIONS);
        exchange(get(ME).header(AUTHORIZATION, first), null, UNAUTHORIZED);
        exchange(get(ME).header(AUTHORIZATION, second), null, UNAUTHORIZED);
        assertThat(call(delete(sessions), null, OK).required("revoked").asInt()).isZero();
        exchange(get(ME).header(AUTHORIZATION, courseToken()), null, OK);
    }
}
