package com.melonhub.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** 对应需求：R27（见 doc/requirements.md）。 */
class MelonHubPermissionInterceptorTest {
    static class DemoController {
        @RequirePermission("read")
        public void guarded() {
        }

        public void open() {
        }
    }

    @RequirePermission("read")
    static class GuardedBaseController {
        public void guarded() {
        }
    }

    static class InheritedController extends GuardedBaseController {
    }

    @RequirePermission("read")
    interface GuardedApi {
        void guarded();
    }

    static class InterfaceController implements GuardedApi {
        @Override
        public void guarded() {
        }
    }

    @RequirePermission("write")
    static class OverridingController extends InheritedController {
        @RequirePermission("delete")
        public void methodGuarded() {
        }
    }

    private static Stream<HandlerMethod> classGuardedHandlers() throws NoSuchMethodException {
        Method inherited = GuardedBaseController.class.getMethod("guarded");
        return Stream.of(new HandlerMethod(new GuardedBaseController(), inherited),
                new HandlerMethod(new InheritedController(), inherited),
                new HandlerMethod(new InterfaceController(), "guarded"),
                new HandlerMethod(new OverridingController(), inherited));
    }

    private static HandlerMethod handler(String methodName) throws NoSuchMethodException {
        Method method = DemoController.class.getMethod(methodName);
        return new HandlerMethod(new DemoController(), method);
    }

    private MelonHubPermissionInterceptor interceptor() {
        return new MelonHubPermissionInterceptor(new MelonHubAuthorizer(new MelonHubClient("http://127.0.0.1:1", ""), "app") {
            @Override public boolean hasPermission(String token, String operationId) {
                return token.equals("valid") && operationId.equals("read");
            }
        });
    }

    @Test void noAnnotationRequiresNoToken() throws Exception {
        assertThat(interceptor().preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler("open"))).isTrue();
    }

    @Test void identityHeadersNeverReplaceBearerAuthentication() throws Exception {
        for (String header : java.util.List.of("", "Bearer ", "Basic text", "Bearer valid other")) {
            var request = new MockHttpServletRequest();
            request.addHeader("Authorization", header);
            request.addHeader("X-MelonHub-User", "owner");
            var response = new MockHttpServletResponse();
            assertThat(interceptor().preHandle(request, response, handler("guarded"))).isFalse();
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }

    @ParameterizedTest @MethodSource("classGuardedHandlers")
    void inheritedGuardsCheckCurrentToken(HandlerMethod method) throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid");
        var response = new MockHttpServletResponse();
        boolean expected = !(method.getBean() instanceof OverridingController);
        assertThat(interceptor().preHandle(request, response, method)).isEqualTo(expected);
        if (!expected) assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test void methodPermissionTakesPrecedence() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid");
        var response = new MockHttpServletResponse();
        assertThat(interceptor().preHandle(request, response, new HandlerMethod(new OverridingController(), "methodGuarded"))).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }
}
