package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class R35_RejectsAllViolationsTogetherAndDoesNotWriteEitherRelationHttpTest extends ConstraintMatrixHttpFixture {
    @ParameterizedTest @MethodSource("scopes")
    void rejectsAllViolationsTogetherAndDoesNotWriteEitherRelation(String scope) throws Exception {
        boolean users = USERS_SCOPE.equals(scope);
        long subject = role(ROLE, NONE, NONE);
        long a = users ? subject : permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long b = users ? role(SECOND, NONE, NONE) : permission(a1, a, PAGE, PermissionKind.PAGE);
        long limit = create(RULES, body(scope, CARD, EMPTY_ONLY), CREATED);
        long pair = create(RULES, body(scope, EXCLUDE, params(scope, EXCLUDE, List.of(a, b))), CREATED);
        var rejected = users ? call(put(grants()), Map.of("roleIds", Set.of(a, b)), CONFLICT)
                : call(put(rolePath(subject)), roleBody(ROLE, NONE, Set.of(a, b), true), CONFLICT);
        assertThat(rejected.required("violations").findValuesAsText("constraintId"))
                .containsExactlyInAnyOrder(Long.toString(limit), Long.toString(pair));
        if (users) assertGrants();
        else assertThat(item(ROLES, subject).required("permissionIds").size()).isZero();
    }
}
