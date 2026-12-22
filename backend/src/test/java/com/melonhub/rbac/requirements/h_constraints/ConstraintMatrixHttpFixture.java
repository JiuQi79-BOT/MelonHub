package com.melonhub.rbac.requirements.h_constraints;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.melonhub.rbac.requirements.support.RequirementHttpSupport;
import java.util.*;

/** R35。独立列出各候选集合预期，避免测试照抄生产判断。 */
abstract class ConstraintMatrixHttpFixture extends RequirementHttpSupport {
    protected static final String USERS_SCOPE = "USER_ROLE", PERMISSIONS_SCOPE = "ROLE_PERMISSION";
    protected static final String CARD = "CARDINALITY", EXCLUDE = "MUTUAL_EXCLUSION", REQUIRE = "CO_OCCURRENCE";
    protected static final String THIRD = "third", STATUS = RULES + "/status", SWITCH = "/enabled";
    protected static final String MIN = "minimum", MAX = "maximum";
    protected static final List<String> SCOPES = List.of(USERS_SCOPE, PERMISSIONS_SCOPE);
    protected static final List<String> PAIRS = List.of(EXCLUDE, REQUIRE);
    protected static final List<String> FILTERS = List.of("applicationId", "roleId", "userId");
    protected static final List<Object> BAD_IDS = Arrays.asList(null, 0, -1, 1.5, "1", true, List.of(1));
    protected static final List<Map<String,Object>> INVALID = List.of(
            Map.of(), Map.of(MAX, -1), Map.of(MIN, -1), Map.of(MAX, 2_147_483_648L), Map.of(MIN, 2_147_483_648L),
            Map.of(MIN, 2, MAX, 1), Map.of(MAX, 1.5), Map.of(MIN, "1"), Map.of(MAX, true),
            Map.of(MAX, 1, "kind", "DOMAIN"), Map.of(MAX, 1, "departmentId", 1));
    protected static final Map<String,Object> FULL_RANGE = Map.of(MIN, 0, MAX, Integer.MAX_VALUE);
    protected static final Map<String,Object> EMPTY_ONLY = Map.of(MAX, 0);
    protected static final String UNKNOWN_TYPE = "UNREGISTERED";
    // 三个候选关系的全部八个子集，按空集、单项、双项、全部的顺序列出预期。
    protected static final List<List<Integer>> INPUTS = List.of(List.of(), List.of(0), List.of(1), List.of(2),
            List.of(0, 1), List.of(0, 2), List.of(1, 2), List.of(0, 1, 2));
    protected static final Map<String,Object> ONE_TO_TWO = Map.of(MIN, 1, MAX, 2);
    protected record Rule(String type, List<Integer> results) {}
    protected static final List<Rule> CASES = List.of(
            new Rule(CARD,    List.of(CONFLICT, OK, OK, OK, OK, OK, OK, CONFLICT)),
            new Rule(EXCLUDE, List.of(OK, OK, OK, OK, CONFLICT, OK, OK, CONFLICT)),
            new Rule(REQUIRE, List.of(OK, CONFLICT, OK, OK, OK, CONFLICT, OK, OK)));
    protected static List<String> scopes() { return SCOPES; }

    protected static Map<String,Object> body(String scope, String type, Map<String,Object> params) {
        return Map.of("scope", scope, "type", type, "params", params, "enabled", true);
    }
    protected static Map<String,Object> params(String scope, String type, List<Long> values) {
        String end = USERS_SCOPE.equals(scope) ? "RoleId" : "PermissionId";
        return switch (type) {
            case CARD -> ONE_TO_TWO;
            case EXCLUDE -> Map.of("left"+end, values.get(0), "right"+end, values.get(1));
            case REQUIRE -> Map.of("required"+end, values.get(0), "companion"+end, values.get(1));
            default -> throw new IllegalArgumentException(type);
        };
    }
}
