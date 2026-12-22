package com.melonhub.rbac.requirements.b_rbac_domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.ApiCatalogContracts.*;
import com.melonhub.rbac.dto.AuthorizationContracts.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class Grant_CatalogConflictPreviewAndImportAreNonMutatingHttpTest extends GrantAndGovernanceHttpFixture {
    @Test void catalogConflictPreviewAndImportAreNonMutating() throws Exception {
        String api = catalog(a1);
        for (List<OperationInput> rows : BAD_CATALOGS) {
            var input = new ImportInput(VERSION, rows);
            var result = call(post(api + "/preview"), input, OK);
            assertThat(result.findValuesAsText("change")).contains("CONFLICT");
            assertThat(view(api).size()).isZero();
            call(post(api + "/import"), input, CONFLICT);
            assertThat(view(api).size()).isZero();
        }
    }
}
