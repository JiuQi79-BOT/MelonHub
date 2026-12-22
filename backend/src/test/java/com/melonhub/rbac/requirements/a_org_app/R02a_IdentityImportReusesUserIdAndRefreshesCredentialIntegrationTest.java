package com.melonhub.rbac.requirements.a_org_app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class R02a_IdentityImportReusesUserIdAndRefreshesCredentialIntegrationTest extends R02a_UserBulkImportIntegrationFixture {
    @DisplayName("R2a 身份导入支持首次建账号和确定性更新，拒绝不存在的部门")
    @Test void identityImportReusesUserIdAndRefreshesCredential() throws Exception {
        String username = external + NEW_RECORD;
        JsonNode created = call(post(IDENTITY_IMPORT), identity(username, NAME, SHORT_PASSWORD, List.of(d1)), OK);
        user = created.path("items").path(0).path("userId").asLong();
        assertThat(user).isPositive();
        long login = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long role = role(ROLE, NONE, Set.of(login));
        call(put(grant(role)), Map.of(), OK);
        identityLogin(username, SHORT_PASSWORD, OK);

        JsonNode updated = call(post(IDENTITY_IMPORT), identity(username, UPDATED, NEW_PASSWORD, List.of()), OK);
        assertThat(updated.required("total").asInt()).isEqualTo(1);
        assertThat(updated.path("items").path(0).path("status").asText()).isEqualTo("imported");
        assertThat(updated.path("items").path(0).path("userId").asLong()).isEqualTo(user);
        identityLogin(username, SHORT_PASSWORD, UNAUTHORIZED);
        identityLogin(username, NEW_PASSWORD, OK);
        assertThat(findUser(username).path("name").asText()).isEqualTo(UPDATED);
        assertThat(findUser(username).path("departmentIds")).isEmpty();
        assertGrants(role);

        call(post(IDENTITY_IMPORT), identity(username, BAD_NAME, SHORT_PASSWORD, List.of(UNKNOWN)), MISSING);
        assertThat(findUser(username).path("name").asText()).isEqualTo(UPDATED);
        identityLogin(username, NEW_PASSWORD, OK);
    }
}
