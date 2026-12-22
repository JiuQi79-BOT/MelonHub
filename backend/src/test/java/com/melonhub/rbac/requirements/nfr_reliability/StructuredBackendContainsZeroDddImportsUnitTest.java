package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class StructuredBackendContainsZeroDddImportsUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-02 结构化后端（service.structured）严禁混入任何 DDD 领域或应用对象")
    void structuredBackendContainsZeroDddImports() throws IOException {
        List<Path> files = javaFilesUnder("service/structured");
        assertThat(files).hasSizeGreaterThanOrEqualTo(11);
        ArrayList<String> violations = new ArrayList<String>();
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                if (imp.startsWith("com.melonhub.rbac.service.ddd.")) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
