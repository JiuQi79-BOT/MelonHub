package com.melonhub.rbac.requirements.nfr_reliability;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 独立用例。 */
class OuterLayersDependOnlyOnServicePortsUnitTest extends ArchitectureBoundaryUnitFixture {
    @Test
    @DisplayName("ARCH-01 控制器、安全过滤器与 DemoData 仅依赖 service.port，不直接耦合 structured 或 ddd 实现")
    void outerLayersDependOnlyOnServicePorts() throws IOException {
        ArrayList<String> violations = new ArrayList<String>();
        ArrayList<Path> files = new ArrayList<Path>();
        files.addAll(javaFilesUnder("controller"));
        files.addAll(javaFilesUnder("security"));
        files.add(MAIN_ROOT.resolve("config/DemoData.java"));
        for (Path file : files) {
            for (String imp : importsOf(file)) {
                if (imp.startsWith("com.melonhub.rbac.service.structured.")
                        || imp.startsWith("com.melonhub.rbac.service.ddd.")) {
                    violations.add(file.getFileName() + " -> " + imp);
                }
            }
        }
        assertThat(violations).isEmpty();
    }
}
