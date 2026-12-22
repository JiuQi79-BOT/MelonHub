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

class GlobalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignmentsIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void globalApprovalAndReviewConfirmAllApplicationsAndPreserveRegrantedAssignments() throws Exception {
        long role = role(Set.of(buttonOne, loginTwo), Set.of());
        String firstKey = (String) r.createKey(a1, new Requests.ApiKey(ACCESS_REQUEST_KEY_NAME, null), ACTOR).get("apiKey");
        String caller = GLOBAL_USER_PREFIX + suffix;
        long requestId = responseId(mvc.perform(post(ACCESS_REQUESTS).header(APPLICATION_KEY_HEADER, firstKey)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("externalId", caller,
                        "roleId", role, "reason", ACCESS_REQUEST_REASON, "durationDays", APPLICATION_GRANT_DURATION_DAYS))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        send(get(GOVERNANCE).param("status", PENDING), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].applicationIds.length()").value(2));
        String scoped = login(account(AdminPrincipal.APP_ADMIN, List.of(a1)));
        mvc.perform(get(GOVERNANCE).header(AUTHORIZATION_HEADER, scoped).param("status", PENDING))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        String decision = GOVERNANCE + "/" + requestId + DECISION;
        Map<String, Object> approval = Map.of("decision", APPROVE, "applicationIds", List.of(a1, a2));
        mvc.perform(post(decision).header(AUTHORIZATION_HEADER, scoped).contentType(MediaType.APPLICATION_JSON).content(json(approval)))
                .andExpect(status().isForbidden());
        send(post(decision), Map.of("decision", APPROVE, "applicationIds", List.of(a1))).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(post(decision), approval).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(APPROVED))
                .andExpect(jsonPath("$.grantId").isNotEmpty()).andExpect(jsonPath("$.expiresAt").isNotEmpty());
        send(post(decision), approval).andExpect(status().isConflict());
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        Map<String, Object> review = Map.of("userId", user, "roleId", role, "reason", ACCESS_REVIEW_REASON);
        long oldReviewId = responseId(send(post(GOVERNANCE + REVIEWS), review).andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationIds.length()").value(2)).andReturn().getResponse().getContentAsByteArray());
        String oldReview = GOVERNANCE + "/" + oldReviewId + DECISION;
        Map<String, Object> revoke = Map.of("decision", REVOKE, "applicationIds", List.of(a1, a2));
        mvc.perform(post(oldReview).header(AUTHORIZATION_HEADER, scoped).contentType(MediaType.APPLICATION_JSON).content(json(revoke)))
                .andExpect(status().isForbidden());
        send(put(grantPath(role)), Map.of()).andExpect(status().isOk());
        send(post(oldReview), revoke).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(SKIPPED));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(true));

        long currentReviewId = responseId(send(post(GOVERNANCE + REVIEWS), review).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        send(post(GOVERNANCE + "/" + currentReviewId + DECISION), revoke).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(REVOKED));
        send(get(effectivePath(a1)), null).andExpect(jsonPath("$.loginAllowed").value(false));
        send(get(effectivePath(a2)), null).andExpect(jsonPath("$.loginAllowed").value(false));
    }
}
