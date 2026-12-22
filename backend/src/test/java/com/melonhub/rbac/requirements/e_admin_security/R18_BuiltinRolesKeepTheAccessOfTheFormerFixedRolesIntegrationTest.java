package com.melonhub.rbac.requirements.e_admin_security;

import java.util.ArrayList;
import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.security.AdminFunction;
import com.melonhub.rbac.security.RequiresFunction;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

/** R18 独立用例。 */
class R18_BuiltinRolesKeepTheAccessOfTheFormerFixedRolesIntegrationTest extends R18_AdminFunctionGuardIntegrationFixture {
    @DisplayName("R18 内置管理员角色权限与既有规则及 platformAdminOnly 一致")
    @Test
    void builtinRolesKeepTheAccessOfTheFormerFixedRoles() {
        HashMap<String, Set<String>> granted = new HashMap<String, Set<String>>();
        for (Map<String, Object> row : db.queryForList("SELECT role_code,function_code FROM admin_role_functions WHERE role_code IN ('SUPER_ADMIN','ADMIN','APP_ADMIN','AUDITOR')"))
            granted.computeIfAbsent((String) row.get("role_code"), k -> new TreeSet<>()).add((String) row.get("function_code"));
        Map<String, HandlerMethod> handlers = consoleHandlers();
        ArrayList<String> mismatches = new java.util.ArrayList<String>();
        List<String> lines = FORMER_ACCESS.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
        assertThat(lines).hasSize(40);
        for (String line : lines) {
            String endpoint = line.substring(0, line.lastIndexOf(' '));
            Set<String> expected = FORMER_CHECK.get(line.substring(line.lastIndexOf(' ') + 1));
            HandlerMethod handler = handlers.get(endpoint);
            if (handler == null) { mismatches.add(endpoint + ": endpoint no longer exists"); continue; }
            List<String> functions = Arrays.stream(handler.getMethodAnnotation(RequiresFunction.class).value()).map(AdminFunction::code).toList();
            TreeSet<String> allowed = ALL.stream().filter(role -> functions.stream().anyMatch(granted.getOrDefault(role, Set.of())::contains))
                    .collect(Collectors.toCollection(TreeSet::new));
            if (!allowed.equals(new TreeSet<>(expected))) mismatches.add(endpoint + ": allowed " + allowed + ", formerly " + new TreeSet<>(expected));
        }
        assertThat(mismatches).isEmpty();
    }
}
