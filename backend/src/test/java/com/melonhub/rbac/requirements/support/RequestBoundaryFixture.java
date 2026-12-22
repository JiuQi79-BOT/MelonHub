package com.melonhub.rbac.requirements.support;

import static com.melonhub.rbac.requirements.support.RequestParameterTable.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import jakarta.validation.Validation;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;

/** 每例从一份合法 JSON 出发，分别验证反序列化和 Bean Validation。 */
abstract class RequestBoundaryFixture {
    protected static final JsonMapper JSON = JsonMapper.builder().findAndAddModules().build();
    protected static final jakarta.validation.ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll static void close() { FACTORY.close(); }

    protected void verify(Body spec, Map<String, Object> input, String field, boolean expected) throws Exception {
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
