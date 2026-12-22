package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_BatchRejectsDuplicatesMissingDisabledAndExpiredRowsWithoutPartialGrantsHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void batchRejectsDuplicatesMissingDisabledAndExpiredRowsWithoutPartialGrants() throws Exception {
        long reader = role(ROLE, NONE, NONE);
        long writer = role(SECOND, NONE, NONE);
        GrantImportRow one = new GrantImportRow(external, ROLE, null);
        GrantImportRow two = new GrantImportRow(external, SECOND, null);
        importRows(BAD, one, one);
        importRows(BAD, one, new GrantImportRow(external, SECOND, PAST));
        importRows(CONFLICT, one, new GrantImportRow(ABSENT, SECOND, null));
        importRows(CONFLICT, one, new GrantImportRow(external, ABSENT, null));
        call(put(rolePath(writer)), roleBody(SECOND, NONE, NONE, false), OK);
        importRows(CONFLICT, one, two);
        assertGrants();
        call(put(rolePath(writer)), roleBody(SECOND, NONE, NONE, true), OK);
        long constraint = create(RULES, Map.of("scope", USER_ROLE, "type", MUTEX, "enabled", true,
                "params", Map.of("leftRoleId", reader, "rightRoleId", writer)), CREATED);
        importRows(CONFLICT, one, two);
        assertGrants();
        call(delete(RULES + "/" + constraint), null, OK);
        assertThat(importRows(OK, one, two).required("created").intValue()).isEqualTo(2);
        assertThat(importRows(OK, one, two).required("unchanged").intValue()).isEqualTo(2);
        assertThat(importRows(OK, new GrantImportRow(external, ROLE, later)).required("updated").intValue()).isOne();
        assertGrants(reader, writer);
        assertThat(view(grants()).findValuesAsText("expiresAt")).contains(later.toString());
    }
}
