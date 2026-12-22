package com.melonhub.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** 对应需求：R27（见 doc/requirements.md）。 */
class MelonHubPermissionInterceptorTest {
    private static final String READ = "read";
    private static final String WRITE = "write";
    private static final String DELETE = "delete";
    private static final String VALID = "valid";
    private static final String VALID_BEARER = "Bearer " + VALID;
    private static final String GUARDED = "guarded";
    private static final String OPEN = "open";
    private static final String OVERRIDE = "methodGuarded";
    private static final String AUTHORIZATION = "Authorization";
    private static final List<String> VALID_HEADERS = List.of(VALID_BEARER, "bearer " + VALID, "bEaReR " + VALID);
    private static final List<String> INVALID_HEADERS = Arrays.asList(null, "", "Bearer", "Bearer ", "Basic valid",
            "Bearer  valid", "Bearer valid ", "Bearer valid other", "Bearer valid\tother");
    private static final List<String> DENIED_HEADERS = List.of("Bearer x", "Bearer revoked", "Bearer other-audience");
    private static final ObjectMapper JSON = new ObjectMapper();

    static class DemoController {
        @RequirePermission(READ)
        public void guarded() {
        }

        public void open() {
        }
    }

    @RequirePermission(READ)
    static class GuardedBaseController {
        public void guarded() {
        }
    }

    static class InheritedController extends GuardedBaseController {
    }

    @RequirePermission(READ)
    interface GuardedApi {
        void guarded();
    }

    static class InterfaceController implements GuardedApi {
        @Override
        public void guarded() {
        }
    }

    @RequirePermission(WRITE)
    static class OverridingController extends InheritedController {
        @RequirePermission(DELETE)
        public void methodGuarded() {
        }
    }

    private record HandlerCase(HandlerMethod handler, String operation, boolean allowed) { }
    private record Call(String token, String operation) { }

    private static Stream<HandlerCase> handlers() throws NoSuchMethodException {
        Method inherited = GuardedBaseController.class.getMethod(GUARDED);
        return Stream.of(new HandlerCase(new HandlerMethod(new GuardedBaseController(), inherited), READ, true),
                new HandlerCase(new HandlerMethod(new InheritedController(), inherited), READ, true),
                new HandlerCase(new HandlerMethod(new InterfaceController(), GUARDED), READ, true),
                new HandlerCase(new HandlerMethod(new OverridingController(), inherited), WRITE, false),
                new HandlerCase(new HandlerMethod(new OverridingController(), OVERRIDE), DELETE, false));
    }

    private final java.util.ArrayList<Call> calls = new java.util.ArrayList<>();
    private final MelonHubPermissionInterceptor interceptor = new MelonHubPermissionInterceptor(
            new MelonHubAuthorizer(new MelonHubClient("http://127.0.0.1:1", null), "app") {
                @Override
                public boolean hasPermission(String token, String operationId) {
                    calls.add(new Call(token, operationId));
                    return token.equals(VALID) && operationId.equals(READ);
                }
            });

    @Test
    void unannotatedAndNonControllerHandlersRequireNoToken() throws Exception {
        assertThat(interceptor.preHandle(request(null), new MockHttpServletResponse(), demo(OPEN))).isTrue();
        assertThat(interceptor.preHandle(request(null), new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(calls).isEmpty();
    }

    @Test
    void identityHeadersNeverReplaceBearerAuthentication() throws Exception {
        for (String header : INVALID_HEADERS) {
            var response = new MockHttpServletResponse();
            assertThat(interceptor.preHandle(request(header), response, demo(GUARDED))).isFalse();
            assertError(response, 401, "UNAUTHORIZED");
        }
        assertThat(calls).isEmpty();
    }

    @Test
    void acceptsCaseInsensitiveBearerPrefixAndForwardsTheTokenUnchanged() throws Exception {
        for (String header : VALID_HEADERS) {
            var response = new MockHttpServletResponse();
            assertThat(interceptor.preHandle(request(header), response, demo(GUARDED))).isTrue();
            assertThat(response.getContentAsByteArray()).isEmpty();
        }
        assertThat(calls).hasSize(VALID_HEADERS.size()).allMatch(call -> call.equals(new Call(VALID, READ)));
    }

    @Test
    void presentButUnprivilegedTokensReturnForbidden() throws Exception {
        for (String header : DENIED_HEADERS) {
            var response = new MockHttpServletResponse();
            assertThat(interceptor.preHandle(request(header), response, demo(GUARDED))).isFalse();
            assertError(response, 403, "FORBIDDEN");
        }
        assertThat(calls).hasSize(DENIED_HEADERS.size());
    }

    @ParameterizedTest
    @MethodSource("handlers")
    void inheritedAndMethodGuardsSelectTheMostSpecificOperation(HandlerCase scenario) throws Exception {
        var response = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(request(VALID_BEARER), response, scenario.handler())).isEqualTo(scenario.allowed());
        assertThat(calls).containsExactly(new Call(VALID, scenario.operation()));
        if (!scenario.allowed()) assertError(response, 403, "FORBIDDEN");
    }

    private static HandlerMethod demo(String name) throws NoSuchMethodException {
        return new HandlerMethod(new DemoController(), name);
    }

    private static MockHttpServletRequest request(String header) {
        var request = new MockHttpServletRequest();
        if (header != null) request.addHeader(AUTHORIZATION, header);
        request.addHeader("X-MelonHub-User", "other-user");
        request.addHeader("X-MelonHub-Application", "other-app");
        return request;
    }

    private static void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getCharacterEncoding()).isEqualTo("UTF-8");
        var error = JSON.readTree(response.getContentAsByteArray());
        assertThat(error.path("code").asText()).isEqualTo(code);
        assertThat(error.path("message").asText()).isNotBlank();
    }
}
