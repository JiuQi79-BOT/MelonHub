package com.melonhub.rbac.requirements.nfr_reliability;

import java.io.IOException;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/** 独立用例。 */
class AuthorizationDoesNotSwitchByDepartmentOrFeatureFlagTest extends GlobalOnlyArchitectureFixture {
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
