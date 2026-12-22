package com.melonhub.rbac.requirements.support;

import static com.melonhub.rbac.requirements.support.RequestParameterTable.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class Request_EveryFieldHasAnIndependentExpectationTest extends RequestBoundaryFixture {
    @Test void everyFieldHasAnIndependentExpectation() {
        for (Body spec : BODIES) {
            assertThat(spec.fields()).extracting(Field::name).as(spec.type().getName())
                    .containsExactlyElementsOf(Arrays.stream(spec.type().getRecordComponents()).map(RecordComponent::getName).toList());
        }
    }
}
