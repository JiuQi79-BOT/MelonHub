package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class DepartmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplicationsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void departmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplications() throws Exception {
        long d2 = r.department(new Requests.Department(TRANSFER_DEPARTMENT_NAME, TRANSFER_DEPARTMENT_PREFIX + suffix), null, ACTOR);
        String username = TRANSFER_USER_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(EMPLOYEE, username, EMPTY_TEXT, List.of(d1)), PASSWORD, ACTOR);
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String grantId = mapper.readTree(send(put(grantPath(role)), Map.of()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("grantId").asText();
        String bearer = BEARER_PREFIX + mapper.readTree(mvc.perform(post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(FIRST_APP_PREFIX + suffix, SECOND_APP_PREFIX + suffix)))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        for (List<Long> memberships : List.of(List.of(d2), List.of(d1, d2), List.<Long>of())) {
            r.user(new Requests.User(EMPLOYEE, username, EMPTY_TEXT, memberships), user, ACTOR);
            persistence.flush();
            persistence.clear();
            send(get(grantsPath()), null)
                    .andExpect(jsonPath("$[0].grantId").value(grantId)).andExpect(jsonPath("$.length()").value(1));
            for (long app : List.of(a1, a2)) {
                send(get(effectivePath(app)), null).andExpect(status().isOk()).andExpect(jsonPath("$.loginAllowed").value(true));
            }
            mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, bearer).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                    .andExpect(status().isOk());
        }
        send(delete(ADMIN_USERS + "/" + user + SESSIONS), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.revoked").value(1));
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, bearer).header(AUDIENCE_HEADER, FIRST_APP_PREFIX + suffix))
                .andExpect(status().isUnauthorized());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }
}
