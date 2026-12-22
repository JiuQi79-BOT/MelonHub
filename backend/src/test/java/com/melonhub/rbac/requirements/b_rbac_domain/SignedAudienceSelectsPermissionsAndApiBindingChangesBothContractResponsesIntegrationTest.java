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

import com.melonhub.rbac.dto.ApiCatalogContracts.PermissionMapping;
import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.service.port.console.ConsoleIdentityUseCase;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class SignedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponsesIntegrationTest extends GlobalAuthorizationIntegrationFixture {
    @Test
    void signedAudienceSelectsPermissionsAndApiBindingChangesBothContractResponses() throws Exception {
        String firstAppCode = FIRST_APP_PREFIX + suffix;
        String secondAppCode = SECOND_APP_PREFIX + suffix;
        String username = SHARED_IDENTITY_PREFIX + suffix;
        user = identity.provisionUser(new Requests.User(SHARED_IDENTITY_NAME, username, EMPTY_TEXT, List.of()), PASSWORD, ACTOR);
        long assignment = role(Set.of(buttonOne), Set.of());
        send(put(grantPath(assignment)), Map.of()).andExpect(status().isOk());
        MockHttpServletRequestBuilder login = post(IDENTITY_LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(json(new Requests.IdentityLogin(username, PASSWORD, List.of(firstAppCode, secondAppCode))));
        mvc.perform(login).andExpect(status().isForbidden());
        long second = role(Set.of(loginTwo), Set.of());
        send(put(grantPath(second)), Map.of()).andExpect(status().isOk());
        MockHttpServletResponse reply = mvc.perform(login).andExpect(status().isOk()).andReturn().getResponse();
        String token = BEARER_PREFIX + mapper.readTree(reply.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token))
                .andExpect(status().isBadRequest());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, firstAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions[0]").value(ORDERS_PAGE))
                .andExpect(jsonPath("$.permissions[1]").value(APPROVE_ORDER_BUTTON));
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, secondAppCode))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(username))
                .andExpect(jsonPath("$.permissions").isEmpty());
        mvc.perform(get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, ConsoleIdentityUseCase.APPLICATION_CODE))
                .andExpect(status().isUnauthorized());

        String catalog = catalogPath(a1);
        MockHttpServletResponse op = send(post(catalog), ORDER_APPROVAL_BINDING)
                .andExpect(status().isCreated()).andReturn().getResponse();
        long operation = mapper.readTree(op.getContentAsByteArray()).get("id").asLong();
        MockHttpServletRequestBuilder single = get(IDENTITY_API_PERMISSIONS + "/" + ORDER_APPROVAL_AUTHORITY).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, firstAppCode);
        MockHttpServletRequestBuilder list = get(IDENTITY_API_PERMISSIONS).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, firstAppCode);
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        send(put(catalog + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of(buttonOne)))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds[0]").value(ORDER_APPROVAL_AUTHORITY));
        send(put(catalog + "/" + operation + PERMISSION_RESOURCES), new PermissionMapping(Set.of()))
                .andExpect(status().isOk());
        mvc.perform(single).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(list).andExpect(status().isOk()).andExpect(jsonPath("$.operationIds").isEmpty());
        String applicationStatus = ADMIN_APPLICATIONS + "/" + a2 + STATUS;
        MockHttpServletRequestBuilder secondAudience = get(IDENTITY_ME).header(AUTHORIZATION_HEADER, token).header(AUDIENCE_HEADER, secondAppCode);
        send(patch(applicationStatus), DISABLED).andExpect(status().isOk());
        mvc.perform(login).andExpect(status().isForbidden());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        send(patch(applicationStatus), ENABLED).andExpect(status().isOk());
        mvc.perform(secondAudience).andExpect(status().isOk());
        send(delete(grantPath(second)), null).andExpect(status().isNoContent());
        mvc.perform(secondAudience).andExpect(status().isForbidden());
        mvc.perform(post(IDENTITY_LOGOUT).header(AUTHORIZATION_HEADER, token)).andExpect(status().isNoContent());
        mvc.perform(list).andExpect(status().isUnauthorized());
    }
}
