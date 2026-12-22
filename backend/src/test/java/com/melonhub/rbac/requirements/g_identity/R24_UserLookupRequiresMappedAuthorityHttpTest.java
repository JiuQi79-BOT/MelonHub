package com.melonhub.rbac.requirements.g_identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import org.junit.jupiter.api.Test;

class R24_UserLookupRequiresMappedAuthorityHttpTest extends CourseIdentityHttpFixture {
    @Test
    void userLookupRequiresItsOwnMappedAuthorityAndReturnsOnlyTheDirectoryProfile() throws Exception {
        String token = courseToken();
        String profile = PROFILE + username();
        exchange(get(profile), null, UNAUTHORIZED);
        exchange(get(profile).header(AUTHORIZATION, token), null, FORBIDDEN);

        long operation = grantAuthority(LOOKUP);
        JsonNode found = exchange(get(profile).header(AUTHORIZATION, token), null, OK);
        assertThat(found.required("userId").asText()).isEqualTo(username());
        assertThat(found.required("no").asText()).isEqualTo(username());
        assertThat(found.required("name").asText()).isEqualTo(PERSON);
        assertThat(found.size()).isEqualTo(PROFILE_FIELDS);
        exchange(get(PROFILE + PROFILE_MISSING + suffix).header(AUTHORIZATION, token), null, MISSING);
        call(put(catalog(course) + "/" + operation + "/permissions"), new PermissionMapping(NONE), OK);
        exchange(get(profile).header(AUTHORIZATION, token), null, FORBIDDEN);
    }
}
