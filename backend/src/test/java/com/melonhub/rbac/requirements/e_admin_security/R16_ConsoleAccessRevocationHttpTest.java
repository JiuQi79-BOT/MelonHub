package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.melonhub.rbac.dto.AuthorizationContracts.GrantInput;
import org.junit.jupiter.api.Test;

class R16_ConsoleAccessRevocationHttpTest extends UnifiedConsoleLockoutHttpFixture {
    @Test
    void currentConsoleRechecksLoginPermissionAndManagementScopeOnEachRequest() throws Exception {
        String token = BEARER + signIn(target, PASSWORD, null, OK).required("accessToken").asText();
        call(get(PROFILE).header(AUTHORIZATION, token), null, OK);
        call(get(ROLES).header(AUTHORIZATION, token), null, FORBIDDEN);

        authorization.revoke(targetId, roleId, FIXTURE_OWNER);
        call(get(PROFILE).header(AUTHORIZATION, token), null, FORBIDDEN);
        signIn(target, PASSWORD, null, FORBIDDEN);
        assertThat(failures()).isZero();

        authorization.grant(targetId, roleId, new GrantInput(null), target);
        assertThat(call(get(PROFILE).header(AUTHORIZATION, token), null, OK)
                .required("id").longValue()).isEqualTo(targetId);
    }
}
