package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import com.melonhub.rbac.dto.Requests;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_RejectsOrApprovesRequestsAndKeepsReviewsOnlyOnMatchingScopeHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void rejectsOrApprovesRequestsAndKeepsReviewsOnlyOnMatchingScope() throws Exception {
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long id = role(ROLE, NONE, Set.of(root));
        String key = (String) r.createKey(a1, new Requests.ApiKey(KEY_NAME, null), ACTOR).get("apiKey");
        for (int days : BAD_DURATIONS) requestRole(key, id, days, BAD);
        requestRole(key, UNKNOWN, MIN_DAYS, MISSING);
        long rejected = requestRole(key, id, MIN_DAYS, CREATED);
        decide(rejected, KEEP, Set.of(a1), BAD);
        decide(rejected, REJECT, EMPTY_APPS, CONFLICT);
        assertThat(decide(rejected, REJECT, Set.of(a1), OK)).isEqualTo(REJECTED);
        decide(rejected, REJECT, Set.of(a1), CONFLICT);
        assertGrants();
        var review = new GlobalReviewInput(user, id, PURPOSE);
        call(post(REVIEWS), review, MISSING);
        long approved = requestRole(key, id, MAX_DAYS, CREATED);
        assertThat(decide(approved, APPROVE, Set.of(a1), OK)).isEqualTo(APPROVED);
        assertGrants(id);
        long open = create(REVIEWS, review, CREATED);
        decide(open, APPROVE, Set.of(a1), BAD);
        decide(open, KEEP, Set.of(a2), CONFLICT);
        assertThat(decide(open, KEEP, Set.of(a1), OK)).isEqualTo(KEPT);
        decide(open, REVOKE, Set.of(a1), CONFLICT);
        decide(UNKNOWN, REJECT, Set.of(a1), MISSING);
        assertGrants(id);
    }
}
