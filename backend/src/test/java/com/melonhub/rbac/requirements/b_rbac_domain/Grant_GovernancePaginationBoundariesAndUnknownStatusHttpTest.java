package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_GovernancePaginationBoundariesAndUnknownStatusHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void governancePaginationBoundariesAndUnknownStatus() throws Exception {
        for (int size : VALID_SIZES) call(get(GOVERNANCE).param("size", "" + size), null, OK);
        for (int size : INVALID_SIZES) call(get(GOVERNANCE).param("size", "" + size), null, BAD);
        for (int page : INVALID_PAGES) call(get(GOVERNANCE).param("page", "" + page), null, BAD);
        call(get(GOVERNANCE).param("status", ABSENT), null, BAD);
    }
}
