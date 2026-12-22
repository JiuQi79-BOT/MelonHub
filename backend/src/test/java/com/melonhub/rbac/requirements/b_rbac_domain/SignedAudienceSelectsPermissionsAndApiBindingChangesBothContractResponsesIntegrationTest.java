package com.melonhub.rbac.requirements.b_rbac_domain;

import org.springframework.mock.web.MockHttpServletResponse;
import com.melonhub.rbac.service.port.constraint.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.melonhub.rbac.dto.ApiCatalogContracts.Method;
import com.melonhub.rbac.dto.ApiCatalogContracts.OperationInput;
import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 独立用例。 */
@org.springframework.context.annotation.Import(GlobalAuthorizationIntegrationFixture.Extension.class)
class SignedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponsesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses() throws Exception {
        String firstAppCode = "s1-" + suffix;
        String secondAppCode = "s2-" + suffix;
        String username = "shared-identity-" + suffix;
        user = identity.provisionUser(new Requests.User("统一身份", username, "", List.of()), PASSWORD, "test");
        long assignment = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        MockHttpServletRequestBuilder login = post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(firstAppCode, secondAppCode))));
        mvc.perform(login).andExpect(status().isForbidden());
        long second = role(Set.of(loginTwo), Set.of());
        send(put(grantPath(second)), Map.of()).andExpect(status().isOk());
        MockHttpServletResponse reply = mvc.perform(login).andExpect(status().isOk()).andReturn().getResponse();
        String token = "Bearer " + mapper.readTree(reply.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/auth/me").header("Authorization", token))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", firstAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions[0]").value("orders"))
                .andExpect(jsonPath("$.permissions[1]").value("orders:approve"));
        mvc.perform(get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", secondAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions").isEmpty());
        mvc.perform(get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", "melonhub-console"))
                .andExpect(status().isUnauthorized());

        String catalog = AUTHORIZATION + "/applications/" + a1 + "/api-catalog";
        MockHttpServletResponse op = send(post(catalog), new OperationInput("approveOrder", "审批", Method.POST, "/orders/{id}", true, "OA"))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(op.getContentAsByteArray()).get("id").asLong();
        MockHttpServletRequestBuilder single = get("/auth/api-permissions/OA").header("Authorization", token).header("X-MelonHub-Application", firstAppCode);
        MockHttpServletRequestBuilder list = get("/auth/api-permissions").header("Authorization", token).header("X-MelonHub-Application", firstAppCode);
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        send(put(catalog + "/" + operation + "/permissions"), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value("OA"));
        send(put(catalog + "/" + operation + "/permissions"), new PermissionMapping(Set.of()))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        String applicationStatus = "/api/admin/applications/" + a2 + "/status";
        MockHttpServletRequestBuilder secondAudience = get("/auth/me").header("Authorization", token).header("X-MelonHub-Application", secondAppCode);
        send(patch(applicationStatus), new Requests.Enabled(false)).andExpect(status().isOk());
        mvc.perform(login).andExpect(status().isForbidden());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        send(patch(applicationStatus), new Requests.Enabled(true)).andExpect(status().isOk());
        mvc.perform(secondAudience).andExpect(status().isOk());
        send(delete(grantPath(second)), null).andExpect(status().isNoContent());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        mvc.perform(post("/auth/logout").header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(list).andExpect(status().isUnauthorized());
    }
}
