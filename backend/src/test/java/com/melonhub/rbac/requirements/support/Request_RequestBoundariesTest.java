package com.melonhub.rbac.requirements.support;

import static com.melonhub.rbac.requirements.support.RequestParameterTable.*;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

class Request_RequestBoundariesTest extends RequestBoundaryFixture {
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
}
