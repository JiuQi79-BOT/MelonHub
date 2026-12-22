package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R35_ValidatesBothEndpointsAndAllRuleParameterBoundsHttpTest extends ConstraintMatrixHttpFixture {
    @ParameterizedTest @MethodSource("scopes")
    void validatesBothEndpointsAndAllRuleParameterBounds(String scope) throws Exception {
        int initial = view(RULES).size();
        for (var bad : INVALID) call(post(RULES), body(scope, CARD, bad), BAD);
        call(post(RULES), body(scope, UNKNOWN_TYPE, FULL_RANGE), BAD);
        for (String key : FILTERS) {
            for (Object value : BAD_IDS) {
                Map<String,Object> invalid = new HashMap<>(FULL_RANGE);
                invalid.put(key, value);
                call(post(RULES), body(scope, CARD, invalid), BAD);
            }
        }
        for (String type : PAIRS) {
            var pair = params(scope, type, List.of(1L, 2L));
            call(post(RULES), body(scope, type, params(scope, type, List.of(1L, 1L))), BAD);
            for (String end : pair.keySet()) {
                var invalid = new HashMap<>(pair);
                invalid.remove(end);
                call(post(RULES), body(scope, type, invalid), BAD);
                for (Object value : BAD_IDS) {
                    invalid.put(end, value);
                    call(post(RULES), body(scope, type, invalid), BAD);
                }
            }
        }
        assertThat(view(RULES).size()).isEqualTo(initial);
        long id = create(RULES, body(scope, CARD, FULL_RANGE), CREATED);
        String path = RULES + "/" + id;
        call(put(path), body(scope, CARD, INVALID.get(0)), BAD);
        assertThat(item(RULES, id).required("params").required(MAX).intValue()).isEqualTo(Integer.MAX_VALUE);
        call(put(path), body(scope, CARD, EMPTY_ONLY), OK);
        assertThat(item(RULES, id).required("params").required(MAX).intValue()).isZero();
        for (boolean enabled : List.of(false, true)) {
            call(put(path + SWITCH), Map.of("enabled", enabled), OK);
            assertThat(item(RULES, id).required("enabled").asBoolean()).isEqualTo(enabled);
        }
        call(delete(path), null, OK);
        call(delete(path), null, MISSING);
        call(put(path + SWITCH), Map.of("enabled", true), MISSING);
        call(put(path), body(scope, CARD, FULL_RANGE), MISSING);
    }
}
