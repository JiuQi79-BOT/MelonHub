package com.melonhub.rbac.requirements.h_constraints;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.dto.AuthorizationContracts.PermissionKind;
import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** R35。独立列出各候选集合预期，避免测试照抄生产判断。 */
class ConstraintMatrixHttpTest extends RequirementHttpSupport {
    private static final String USERS_SCOPE = "USER_ROLE", PERMISSIONS_SCOPE = "ROLE_PERMISSION";
    private static final String CARD = "CARDINALITY", EXCLUDE = "MUTUAL_EXCLUSION", REQUIRE = "CO_OCCURRENCE";
    private static final String THIRD = "third", STATUS = RULES + "/status", SWITCH = "/enabled";
    private static final String MIN = "minimum", MAX = "maximum";
    private static final List<String> SCOPES = List.of(USERS_SCOPE, PERMISSIONS_SCOPE);
    private static final List<String> PAIRS = List.of(EXCLUDE, REQUIRE);
    private static final List<String> FILTERS = List.of("applicationId", "roleId", "userId");
    private static final List<Object> BAD_IDS = Arrays.asList(null, 0, -1, 1.5, "1", true, List.of(1));
    private static final List<Map<String,Object>> INVALID = List.of(
            Map.of(), Map.of(MAX, -1), Map.of(MIN, -1), Map.of(MAX, 2_147_483_648L), Map.of(MIN, 2_147_483_648L),
            Map.of(MIN, 2, MAX, 1), Map.of(MAX, 1.5), Map.of(MIN, "1"), Map.of(MAX, true),
            Map.of(MAX, 1, "kind", "DOMAIN"), Map.of(MAX, 1, "departmentId", 1));
    private static final Map<String,Object> FULL_RANGE = Map.of(MIN, 0, MAX, Integer.MAX_VALUE);
    private static final Map<String,Object> EMPTY_ONLY = Map.of(MAX, 0);
    private static final String UNKNOWN_TYPE = "UNREGISTERED";
    // 三个候选关系的全部八个子集，按空集、单项、双项、全部的顺序列出预期。
    private static final List<List<Integer>> INPUTS = List.of(List.of(), List.of(0), List.of(1), List.of(2),
            List.of(0, 1), List.of(0, 2), List.of(1, 2), List.of(0, 1, 2));
    private static final Map<String,Object> ONE_TO_TWO = Map.of(MIN, 1, MAX, 2);
    private record Rule(String type, List<Integer> results) {}
    private static final List<Rule> CASES = List.of(
            new Rule(CARD,    List.of(CONFLICT, OK, OK, OK, OK, OK, OK, CONFLICT)),
            new Rule(EXCLUDE, List.of(OK, OK, OK, OK, CONFLICT, OK, OK, CONFLICT)),
            new Rule(REQUIRE, List.of(OK, CONFLICT, OK, OK, OK, CONFLICT, OK, OK)));
    private static List<String> scopes() { return SCOPES; }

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

    @Test void applicationProjectionDoesNotCountAnotherApplicationsInheritedRole() throws Exception {
        long local = permission(a1, null, LOGIN, PermissionKind.LOGIN);
        long other = permission(a2, null, LOGIN, PermissionKind.LOGIN);
        long first = role(ROLE, NONE, Set.of(local));
        long second = role(SECOND, NONE, Set.of(other));
        long child = role(THIRD, Set.of(second), NONE);
        long rule = create(RULES, body(USERS_SCOPE, CARD, Map.of("applicationId", a1, MAX, 0)), CREATED);
        call(put(grant(child)), Map.of(), OK);
        call(put(grant(first)), Map.of(), CONFLICT);
        assertGrants(child);
        assertThat(call(get(STATUS).param("userId", ""+user).param("applicationId", ""+a2), null, OK)
                .required("violations").size()).isZero();
        call(put(RULES + "/" + rule), body(USERS_SCOPE, CARD, Map.of("applicationId", a2, MAX, 0)), OK);
        assertThat(call(get(STATUS).param("userId", ""+user), null, OK).required("violations").size()).isOne();
        call(put(RULES + "/" + rule + SWITCH), Map.of("enabled", false), OK);
        assertThat(call(get(STATUS).param("userId", ""+user), null, OK).required("violations").size()).isZero();
    }

    private static Map<String,Object> body(String scope, String type, Map<String,Object> params) {
        return Map.of("scope", scope, "type", type, "params", params, "enabled", true);
    }
    private static Map<String,Object> params(String scope, String type, List<Long> values) {
        String end = USERS_SCOPE.equals(scope) ? "RoleId" : "PermissionId";
        return switch (type) {
            case CARD -> ONE_TO_TWO;
            case EXCLUDE -> Map.of("left"+end, values.get(0), "right"+end, values.get(1));
            case REQUIRE -> Map.of("required"+end, values.get(0), "companion"+end, values.get(1));
            default -> throw new IllegalArgumentException(type);
        };
    }
}
