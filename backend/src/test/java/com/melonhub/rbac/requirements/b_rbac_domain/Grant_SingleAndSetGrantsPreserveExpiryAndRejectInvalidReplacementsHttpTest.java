package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_SingleAndSetGrantsPreserveExpiryAndRejectInvalidReplacementsHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void singleAndSetGrantsPreserveExpiryAndRejectInvalidReplacements() throws Exception {
        long first = role(ROLE, NONE, NONE);
        long second = role(SECOND, NONE, NONE);
        String path = grant(first);
        call(put(path), new GrantInput(PAST), BAD);
        call(put(path), new GrantInput(Instant.now()), BAD);
        call(put(grant(UNKNOWN)), Map.of(), MISSING);
        call(put(AUTH + "/users/" + UNKNOWN + "/roles/" + first), Map.of(), MISSING);
        assertGrants();
        var original = call(put(path), new GrantInput(later), OK);
        assertThat(original.required("expiresAt").asText()).isEqualTo(later.toString());
        call(put(grants()), Map.of("roleIds", List.of(first, second, first)), OK);
        assertGrants(first, second);
        assertThat(view(grants()).findValuesAsText("grantId")).contains(original.required("grantId").asText());
        assertThat(view(grants()).findValuesAsText("expiresAt")).contains(later.toString());
        call(put(grants()), Map.of("roleIds", List.of(first, UNKNOWN)), MISSING);
        assertGrants(first, second);
        call(put(rolePath(second)), roleBody(SECOND, NONE, NONE, false), OK);
        call(put(grants()), Map.of("roleIds", List.of(second)), CONFLICT);
        assertGrants(first, second);
        call(put(path), Map.of(), OK);
        assertThat(view(grants()).findValuesAsText("expiresAt")).doesNotContain(later.toString());
        call(delete(path), null, EMPTY);
        call(delete(path), null, MISSING);
        assertGrants(second);
        call(put(grants()), Map.of("roleIds", List.of()), OK);
        assertGrants();
    }
}
