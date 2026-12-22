package com.melonhub.rbac.requirements.e_admin_security;

import static com.melonhub.rbac.requirements.support.RequestParameterTable.BODIES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.melonhub.rbac.controller.ConsoleIdentityController;
import com.melonhub.rbac.requirements.support.RequestParameterTable.Body;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;

class R16_AnonymousConsolePayloadHttpTest extends UnifiedConsoleLockoutHttpFixture {
    private static final int BAD_REQUEST = 400;
    private static final String REQUIREMENT = "R16";
    private static final Map<String, String> BAD_JSON = Map.of("空请求体", "", "无效 JSON", "{", "非对象", "[]");
    private static final Body LOGIN_BODY = BODIES.stream()
            .filter(body -> body.type() == ConsoleIdentityController.Login.class).findFirst().orElseThrow();

    @TestFactory
    Stream<DynamicTest> unifiedLoginValidatesAnonymousPayloadBeforeAuthenticating() {
        assertThat(LOGIN_BODY.requirement()).isEqualTo(REQUIREMENT);
        Stream.Builder<DynamicTest> tests = Stream.builder();
        BAD_JSON.forEach((label, raw) -> tests.add(dynamicTest(label,
                () -> reject(raw, HttpMessageNotReadableException.class))));
        for (var field : LOGIN_BODY.fields()) {
            for (var probe : field.tests()) {
                if (probe.valid()) continue;
                tests.add(dynamicTest(field.name() + " " + probe.label(), () -> {
                    var body = LOGIN_BODY.valid();
                    body.put(field.name(), probe.value());
                    reject(mapper.writeValueAsString(body), MethodArgumentNotValidException.class);
                }));
            }
        }
        return tests.build();
    }

    private void reject(String payload, Class<? extends Exception> reason) throws Exception {
        var result = mvc.perform(post(CONSOLE_LOGIN).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andReturn();
        assertThat(result.getRequest().getHeader(AUTHORIZATION)).isNull();
        assertThat(result.getResponse().getStatus()).isEqualTo(BAD_REQUEST);
        assertThat(result.getResolvedException()).isInstanceOf(reason);
    }
}
