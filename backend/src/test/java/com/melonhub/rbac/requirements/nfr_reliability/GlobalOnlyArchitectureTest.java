package com.melonhub.rbac.requirements.nfr_reliability;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 防止重新引入按部门存放角色或按配置切换身份权限来源的实现。 */
class GlobalOnlyArchitectureTest {
    @Test
    void retiredModelCannotBeWired() {
        Path root = Path.of("src/main/java/com/melonhub/rbac");
        for (String old : List.of("entity/Role", "entity/Permission", "entity/UserRole", "entity/RolePermission",
                "entity/RoleInheritance", "entity/PermissionContext", "dao/ContextDao", "dao/GovernanceDao",
                "service/port/context/ContextUseCase", "dto/ContextContracts")) {
            assertThat(root.resolve(old + ".java")).doesNotExist();
        }
    }

    @Test
    void authorizationDoesNotSwitchByDepartmentOrFeatureFlag() throws IOException {
        try (java.util.stream.Stream<Path> files = Files.walk(Path.of("src/main"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java") || p.toString().endsWith(".yml")).toList()) {
                if (file.getFileName().toString().matches("V[0-9]+__.*")) continue;
                assertThat(Files.readString(file)).as(file.toString()).doesNotContain(
                        "course-global-enabled", "isLegacyCourse", "domainRoles(", "touchDomain(",
                        "from UserRole ", "from RolePermission ", "FROM user_roles", "FROM role_permissions",
                        "getActiveDepartment(", "permission_contexts");
            }
        }
    }
}
