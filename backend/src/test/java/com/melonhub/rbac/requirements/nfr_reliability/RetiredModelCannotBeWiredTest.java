package com.melonhub.rbac.requirements.nfr_reliability;

import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

/** 独立用例。 */
class RetiredModelCannotBeWiredTest extends GlobalOnlyArchitectureFixture {
    @Test
    void retiredModelCannotBeWired() {
        Path root = Path.of("src/main/java/com/melonhub/rbac");
        for (String old : List.of("entity/Role", "entity/Permission", "entity/UserRole", "entity/RolePermission",
                "entity/RoleInheritance", "entity/PermissionContext", "dao/ContextDao", "dao/GovernanceDao",
                "service/port/context/ContextUseCase", "dto/ContextContracts")) {
            assertThat(root.resolve(old + ".java")).doesNotExist();
        }
    }
}
