package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R35_EverySubsetAndRejectedChangePreservesTheLastAcceptedSetHttpTest extends ConstraintMatrixHttpFixture {
    @ParameterizedTest @MethodSource("scopes")
    void everySubsetAndRejectedChangePreservesTheLastAcceptedSet(String scope) throws Exception {
        boolean users = USERS_SCOPE.equals(scope);
        long root = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long page = permission(a1, root, PAGE, PermissionKind.PAGE);
        long action = permission(a1, page, ACTION, PermissionKind.BUTTON);
        long subject = role(ROLE, NONE, NONE);
        List<Long> values = users ? List.of(subject, role(SECOND, NONE, NONE), role(THIRD, NONE, NONE))
                                  : List.of(root, page, action);
        for (Rule test : CASES) {
            long rule = create(RULES, body(scope, test.type(), params(scope, test.type(), values)), CREATED);
            Set<Long> last = NONE;
            for (int i = 0; i < INPUTS.size(); i++) {
                Set<Long> selected = new LinkedHashSet<>();
                INPUTS.get(i).forEach(index -> selected.add(values.get(index)));
                int expected = test.results().get(i);
                var result = users ? call(put(grants()), Map.of("roleIds", selected), expected)
                        : call(put(rolePath(subject)), roleBody(ROLE, NONE, selected, true), expected);
                if (expected == CONFLICT) {
                    assertThat(result.required("code").asText()).isEqualTo("CONSTRAINT_" + test.type());
                    assertThat(result.required("violations").get(0).required("constraintId").longValue()).isEqualTo(rule);
                } else last = selected;
                if (users) assertGrants(last.stream().mapToLong(Long::longValue).toArray());
                else {
                    List<Long> saved = new ArrayList<>();
                    item(ROLES, subject).required("permissionIds").forEach(node -> saved.add(node.longValue()));
                    assertThat(saved).containsExactlyInAnyOrderElementsOf(last);
                }
            }
            call(delete(RULES + "/" + rule), null, OK);
            if (users) call(put(grants()), Map.of("roleIds", NONE), OK);
            else call(put(rolePath(subject)), roleBody(ROLE, NONE, NONE, true), OK);
        }
    }
}
