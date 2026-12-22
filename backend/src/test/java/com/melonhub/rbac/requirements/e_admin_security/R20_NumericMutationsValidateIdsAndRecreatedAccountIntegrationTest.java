package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.Credentials;
import org.junit.jupiter.api.Test;

class R20_NumericMutationsValidateIdsAndRecreatedAccountIntegrationTest extends R20_AdminAccountIdIntegrationFixture {
    @Test
    void numericMutationsValidateTheirIdsAndLeaveARecreatedAccountIndependent() throws Exception {
        String suffix = Credentials.token().substring(0, SUFFIX_LENGTH);
        String operator = ROOT_PREFIX + suffix;
        String name = USERNAME_PREFIX + suffix;
        auth.createAccount(new Requests.Account(operator, null, ROOT_ROLE, PASSWORD, true, null), auth.principal(bootstrap));
        var principal = auth.principal(operator);
        String bearer = "Bearer " + auth.login(new Requests.Login(operator, PASSWORD)).get("token");
        long oldId = auth.createAccount(new Requests.Account(name, null, AUDITOR, PASSWORD, true, null), principal);

        for (long invalidId : NON_POSITIVE_IDS) assertNumericEndpointStatus(invalidId, bearer, 400);
        assertNumericEndpointStatus(UNKNOWN_ID, bearer, 404);
        mvc.perform(delete(ACCOUNTS + "/" + oldId).header(AUTHORIZATION, bearer)).andExpect(status().isOk());
        long replacement = auth.createAccount(new Requests.Account(name, null, AUDITOR, PASSWORD, true, null), principal);
        assertThat(replacement).isPositive().isNotEqualTo(oldId);
        assertNumericEndpointStatus(oldId, bearer, 404);
        assertThat(auth.login(new Requests.Login(name, PASSWORD)).get("id")).isEqualTo(replacement);
    }
}
