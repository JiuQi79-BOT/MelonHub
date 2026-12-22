package com.melonhub.rbac.requirements.support;

import static com.melonhub.rbac.requirements.support.RequestParameterTable.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.melonhub.rbac.dto.Requests;
import com.melonhub.rbac.security.AdminPrincipal;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 所有实际写入口的非法字段都必须在进入用例之前失败，不能把 401、404 或业务拒绝当作校验通过。 */
class RequestValidationHttpTest extends SecurityIntegrationSupport {
    private static final String BUSINESS = "/api/v1/";
    private static final String ADMIN = "/api/admin/";
    private static final String CURRENT_LOGIN = "/api/auth/console/login", LOGIN_REQUIREMENT = "R16";
    private static final String RESOURCE = "1";
    private static final String TEST_KEY = "contract";
    private static final int INVALID = 400, NOT_LOGGED_IN = 401;
    private static final Set<Class<?>> INVALID_BODY = Set.of(MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class, HttpMessageNotReadableException.class);

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping routes;

    @TestFactory Stream<DynamicTest> everyWriteContract() throws Exception {
        String admin = login(account(AdminPrincipal.SUPER_ADMIN, null));
        String key = (String) r.createKey(a1, new Requests.ApiKey(TEST_KEY, null), TEST_KEY).get("apiKey");
        List<DynamicTest> cases = new ArrayList<>();
        routes.getHandlerMethods().forEach((mapping, handler) -> {
            if (!handler.getBeanType().getPackageName().equals("com.melonhub.rbac.controller")) return;
            for (String template : mapping.getPatternValues()) {
                String path = template.replaceAll("\\{[^}]+}", RESOURCE);
                for (var verb : mapping.getMethodsCondition().getMethods()) {
                    HttpMethod method = HttpMethod.valueOf(verb.name());
                    String title = method + " " + template;
                    if (path.startsWith(ADMIN) || path.startsWith(BUSINESS)) {
                        cases.add(dynamicTest("R18/R22 未认证 " + title, () ->
                            assertThat(mvc.perform(request(method, path)).andReturn().getResponse().getStatus())
                                    .as(title).isEqualTo(NOT_LOGGED_IN)));
                    }
                    Arrays.stream(handler.getMethodParameters()).filter(p -> p.hasParameterAnnotation(RequestBody.class))
                            .forEach(p -> {
                                Body body = BODIES.stream().filter(b -> b.type().equals(p.getParameterType()))
                                        .findFirst().orElseThrow(() -> new AssertionError("缺少参数表 " + title));
                                assertThat(body.requirement().equals(LOGIN_REQUIREMENT)).as(title)
                                        .isEqualTo(path.equals(CURRENT_LOGIN));
                                // R16 由开启统一模式的独立用例匿名请求，不发送兼容模式的管理令牌。
                                if (path.equals(CURRENT_LOGIN)) return;
                                String id = body.requirement() + " " + title;
                                cases.add(dynamicTest(id + " 空请求体", () -> rejected(method, path, admin, key, "", id)));
                                for (Field field : body.fields()) {
                                    for (Probe probe : field.tests()) {
                                        if (probe.valid()) continue;
                                        String label = id + " " + field.name() + " " + probe.label();
                                        cases.add(dynamicTest(label, () -> {
                                            var data = body.valid();
                                            data.put(field.name(), probe.value());
                                            rejected(method, path, admin, key, json(data), label);
                                        }));
                                    }
                                }
                            });
                }
            }
        });
        assertThat(cases).isNotEmpty();
        return cases.stream();
    }

    private void rejected(HttpMethod method, String path, String admin, String key, String payload, String label)
            throws Exception {
        var call = request(method, path).contentType(MediaType.APPLICATION_JSON).content(payload);
        if (path.startsWith(BUSINESS)) call.header("X-API-Key", key);
        else if (path.startsWith(ADMIN) || path.startsWith("/api/auth/")) call.header("Authorization", admin);
        var result = mvc.perform(call).andReturn();
        assertThat(result.getResponse().getStatus()).as(label).isEqualTo(INVALID);
        assertThat(result.getResolvedException()).as(label).isNotNull();
        assertThat(INVALID_BODY).as(label).contains(result.getResolvedException().getClass());
    }
}
