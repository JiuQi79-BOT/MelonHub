package com.melonhub.rbac.requirements.b_rbac_domain;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import org.springframework.mock.web.MockHttpServletResponse;
import com.melonhub.rbac.service.port.constraint.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionInput;
import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.dto.AuthorizationContracts.RoleInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.ImportInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.requirements.support.SecurityIntegrationSupport;
import com.melonhub.rbac.security.AdminPrincipal;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import com.melonhub.rbac.service.port.identity.IdentityUseCase;
import com.melonhub.rbac.service.port.webhook.WebhookUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** R35 互斥规则适用于两个授予顺序和同一批次。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class R35_ExclusionRejectsEitherOrderIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false,true})
    void exclusionRejectsEitherOrderAndSimultaneousGrant(boolean reverse) throws Exception {
        long left = role(Set.of(loginOne),Set.of());
        long right = role(Set.of(loginTwo),Set.of());
        constraint("USER_ROLE","MUTUAL_EXCLUSION",Map.of("leftRoleId",left,"rightRoleId",right));
        send(put(AUTHORIZATION + "/users/" + user + "/roles"),Map.of("roleIds",List.of(left,right)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONSTRAINT_MUTUAL_EXCLUSION"));
        send(put(grantPath(reverse ? right : left)),Map.of()).andExpect(status().isOk());
        send(put(grantPath(reverse ? left : right)),Map.of()).andExpect(status().isConflict());
    }
}
