package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class RbacBusinessPackageDoesNotAccessMongoUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-08 RBAC 业务包不得直接依赖 MongoDB")
    void rbacBusinessPackageDoesNotAccessMongo() throws IOException {
        ArrayList<String> violations = new ArrayList<String>();
        try (Stream<Path> walk = Files.walk(MAIN_ROOT)) {
            for (Path file : walk.filter(path -> path.toString().endsWith(".java")).toList()) {
                for (String imp : importsOf(file)) {
                    if (imp.startsWith("org.springframework.data.mongodb.")
                            || imp.startsWith("com.mongodb.")) {
                        violations.add(file.getFileName() + " -> " + imp);
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
