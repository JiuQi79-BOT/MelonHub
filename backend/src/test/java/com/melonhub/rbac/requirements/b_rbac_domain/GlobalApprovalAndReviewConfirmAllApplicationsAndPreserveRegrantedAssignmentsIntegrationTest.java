package com.melonhub.rbac.requirements.b_rbac_domain;

import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class GlobalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignmentsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void globalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignments() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String request = "/api/v1/global-access-requests";
        String governance = AUTHORIZATION + "/governance";
        String firstKey = (String) r.createKey(a1, new Requests.ApiKey("角色申请调用方", null), "test").get("apiKey");
        String caller = "global-user-" + suffix;
        long requestId = responseId(mvc.perform(post(request).header("X-API-Key", firstKey)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("externalId", caller,
                        "roleId", role, "reason", "跨应用岗位申请", "durationDays", 30))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        send(get(governance).param("status", "PENDING"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].applicationIds.length()").value(2));
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        mvc.perform(get(governance).header("Authorization", scoped).param("status", "PENDING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        String decision = governance + "/" + requestId + "/decision";
        Map<String, Object> approval = Map.of("decision", "APPROVE", "applicationIds", List.of(a1, a2));
        mvc.perform(post(decision).header("Authorization", scoped).contentType(MediaType.APPLICATION_JSON).content(json(approval)))
                .andExpect(status().isForbidden());
        send(post(decision), Map.of("decision", "APPROVE", "applicationIds", List.of(a1))).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(post(decision), approval).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.grantId").isNotEmpty()).andExpect(jsonPath("$.expiresAt").isNotEmpty());
        send(post(decision), approval).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        Map<String, Object> review = Map.of("userId", user, "roleId", role, "reason", "复核原始授予");
        long oldReviewId = responseId(send(post(governance + "/reviews"), review).andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationIds.length()").value(2)).andReturn().getResponse().getContentAsByteArray());
        String oldReview = governance + "/" + oldReviewId + "/decision";
        Map<String, Object> revoke = Map.of("decision", "REVOKE", "applicationIds", List.of(a1, a2));
        mvc.perform(post(oldReview).header("Authorization", scoped).contentType(MediaType.APPLICATION_JSON).content(json(revoke)))
                .andExpect(status().isForbidden());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(post(oldReview), revoke).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SKIPPED"));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        long currentReviewId = responseId(send(post(governance + "/reviews"), review).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        send(post(governance + "/" + currentReviewId + "/decision"), revoke).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
    }
}
