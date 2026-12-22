package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class BackendImplementationsHaveNoCrossReferencesUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-07 三套业务实现之间不得互相依赖")
    void backendImplementationsHaveNoCrossReferences() throws IOException {
        ArrayList<String> violations = new ArrayList<String>();
        for (String relative : List.of("service/structured", "service/ddd", "service/fullpower")) {
            for (Path file : javaFilesUnder(relative)) {
                for (String imp : importsOf(file)) {
                    if ((relative.startsWith("service/structured") && (imp.startsWith("com.melonhub.rbac.service.ddd.")
                            || imp.startsWith("com.melonhub.rbac.service.fullpower.")))
                            || (relative.startsWith("service/ddd") && (imp.startsWith("com.melonhub.rbac.service.structured.")
                            || imp.startsWith("com.melonhub.rbac.service.fullpower.")))
                            || (relative.startsWith("service/fullpower") && (imp.startsWith("com.melonhub.rbac.service.structured.")
                            || imp.startsWith("com.melonhub.rbac.service.ddd.")))) {
                        violations.add(file.getFileName() + " -> " + imp);
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
