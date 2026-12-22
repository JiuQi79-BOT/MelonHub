package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.security.RequiresFunction;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

/** R18 独立用例。 */
class R18_EveryConsoleEndpointDeclaresAFunctionIntegrationTest extends R18_AdminFunctionGuardIntegrationFixture {
    @DisplayName("R18 每个 /api/admin 控制台接口都声明 @RequiresFunction 管理功能")
    @Test
    void everyConsoleEndpointDeclaresAFunction() {
        Map<String, HandlerMethod> handlers = consoleHandlers();
        assertThat(handlers).hasSizeGreaterThanOrEqualTo(73);
        List<String> undeclared = handlers.entrySet().stream()
                .filter(e -> e.getValue().getMethodAnnotation(RequiresFunction.class) == null
                        || e.getValue().getMethodAnnotation(RequiresFunction.class).value().length == 0)
                .map(Map.Entry::getKey).toList();
        assertThat(undeclared).isEmpty();
    }
}
