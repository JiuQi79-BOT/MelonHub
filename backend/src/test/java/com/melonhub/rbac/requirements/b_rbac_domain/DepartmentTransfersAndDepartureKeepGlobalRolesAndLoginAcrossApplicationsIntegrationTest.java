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

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class DepartmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplicationsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void departmentTransfersAndDepartureKeepGlobalRolesAndLoginAcrossApplications() throws Exception {
        long d2 = r.department(new Requests.Department("调入部门", "next-" + suffix), null, "test");
        String username = "transfer-" + suffix;
        user = identity.provisionUser(new Requests.User("员工", username, "", List.of(d1)), PASSWORD, "test");
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String grantId = mapper.readTree(send(put(grantPath(role)), Map.of()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray()).get("grantId").asText();
        String bearer = "Bearer " + mapper.readTree(mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of("s1-" + suffix, "s2-" + suffix)))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("accessToken").asText();
        for (List<Long> memberships : List.of(List.of(d2), List.of(d1, d2), List.<Long>of())) {
            r.user(new Requests.User("员工", username, "", memberships), user, "test");
            persistence.flush();
            persistence.clear();
            send(get(AUTHORIZATION + "/users/" + user + "/roles"), null)
                    .andExpect(jsonPath("$[0].grantId").value(grantId)).andExpect(jsonPath("$.length()").value(1));
            for (long app : List.of(a1, a2)) {
                send(get(effectivePath(app)), null).andExpect(status().isOk()).andExpect(jsonPath("$.loginAllowed").value(true));
            }
            mvc.perform(get("/auth/me").header("Authorization", bearer).header("X-MelonHub-Application", "s1-" + suffix))
                    .andExpect(status().isOk());
        }
        send(delete("/api/admin/users/" + user + "/sessions"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.revoked").value(1));
        mvc.perform(get("/auth/me").header("Authorization", bearer).header("X-MelonHub-Application", "s1-" + suffix))
                .andExpect(status().isUnauthorized());
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(true));
    }
}
