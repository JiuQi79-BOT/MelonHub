package com.melonhub.rbac.requirements.support;

import static com.melonhub.rbac.requirements.support.RequestParameterTable.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import jakarta.validation.Validation;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** 每例从一份合法 JSON 出发，分别验证反序列化和 Bean Validation。 */
class RequestBoundaryTest {
    private static final JsonMapper JSON = JsonMapper.builder().findAndAddModules().build();
    private static final jakarta.validation.ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll static void close() { FACTORY.close(); }

    @Test void everyFieldHasAnIndependentExpectation() {
        for (Body spec : BODIES) {
            assertThat(spec.fields()).extracting(Field::name).as(spec.type().getName())
                    .containsExactlyElementsOf(Arrays.stream(spec.type().getRecordComponents()).map(RecordComponent::getName).toList());
        }
    }

    @TestFactory Stream<DynamicTest> requestBoundaries() {
        return BODIES.stream().flatMap(spec -> {
            String id = spec.requirement() + " " + spec.type().getCanonicalName().replaceAll("^.*[.](\\w+[.]\\w+)$","$1");
            DynamicTest normal = dynamicTest(id + " 全部合法", () -> verify(spec, spec.valid(), "", true));
            return Stream.concat(Stream.of(normal), spec.fields().stream().flatMap(field -> {
                String title = id + "." + field.name();
                DynamicTest absent = dynamicTest(title + " 缺省", () -> {
                    var input = spec.valid();
                    input.remove(field.name());
                    verify(spec, input, field.name(), field.tests().get(0).valid());
                });
                return Stream.concat(Stream.of(absent), field.tests().stream().map(probe ->
                        dynamicTest(title + " " + probe.label() + (probe.valid() ? " 接受" : " 拒绝"), () -> {
                            var input = spec.valid();
                            input.put(field.name(), probe.value());
                            verify(spec, input, field.name(), probe.valid());
                        })));
            }));
        });
    }

    private void verify(Body spec, Map<String, Object> input, String field, boolean expected) throws Exception {
        Object dto;
        byte[] bytes = JSON.writeValueAsBytes(input);
        try {
            dto = JSON.readValue(bytes, spec.type());
        } catch (JsonProcessingException e) {
            if (expected) throw e;
            assertThat(e).isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class);
            assertThat(((com.fasterxml.jackson.databind.JsonMappingException) e).getPath())
                    .extracting(com.fasterxml.jackson.databind.JsonMappingException.Reference::getFieldName).contains(field);
            return;
        }
        var errors = FACTORY.getValidator().validate(dto);
        assertThat(errors.isEmpty()).as("%s.%s 字段校验", spec.type().getSimpleName(), field).isEqualTo(expected);
        if (!expected) assertThat(errors).allSatisfy(error ->
                assertThat(error.getPropertyPath().iterator().next().getName()).isEqualTo(field));
    }
}
