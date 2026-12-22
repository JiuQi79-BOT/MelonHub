package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class FullPowerApplicationLayerIsIndependentUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-05 FullPower 应用层与 DDD/结构化实现完全隔离")
    void fullPowerApplicationLayerIsIndependent() throws IOException {
        List<Path> files = javaFilesUnder("service/fullpower/application");
        assertThat(files).hasSizeGreaterThanOrEqualTo(10);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                if (imp.startsWith("com.melonhub.rbac.service.ddd.")
                        || imp.startsWith("com.melonhub.rbac.service.structured.")) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
