package com.melonhub.rbac.requirements.e_admin_security;

import static org.assertj.core.api.Assertions.assertThat;
import com.melonhub.rbac.security.AdminFunction;
import java.util.Arrays;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R18 独立用例。 */
class R18_FunctionCatalogMatchesTheDatabaseIntegrationTest extends R18_AdminFunctionGuardIntegrationFixture {
    @DisplayName("R18 AdminFunction 19 项枚举与数据库 admin_functions 表一致")
    @Test
    void functionCatalogMatchesTheDatabase() {
        TreeSet<String> recorded = new TreeSet<>(db.queryForList("SELECT code FROM admin_functions", String.class));
        TreeSet<String> declared = Arrays.stream(AdminFunction.values()).map(AdminFunction::code).collect(Collectors.toCollection(TreeSet::new));
        assertThat(declared).isEqualTo(recorded);
    }
}
